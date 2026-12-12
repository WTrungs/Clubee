package com.clubee.server.modules.attendance.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.ClubMembershipSummary;
import com.clubee.server.modules.account.api.ClubMembershipSummaryProvider;
import com.clubee.server.modules.attendance.dto.AttendanceActivityRefResponse;
import com.clubee.server.modules.attendance.dto.AttendanceCheckInRequest;
import com.clubee.server.modules.attendance.dto.AttendanceCheckInResponse;
import com.clubee.server.modules.attendance.dto.AttendanceCodeResponse;
import com.clubee.server.modules.attendance.entity.AttendanceMethod;
import com.clubee.server.modules.attendance.entity.AttendanceStatus;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionAttendanceRecord;
import com.clubee.server.modules.attendance.repository.SessionAttendanceRecordRepository;
import com.clubee.server.modules.attendance.repository.SessionRepository;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SessionQrService {

	private static final String HMAC_ALGORITHM = "HmacSHA256";

	private static final int EXPIRED_LOOKBACK_BUCKETS = 10;

	private final SessionRepository sessionRepository;

	private final SessionAttendanceRecordRepository recordRepository;

	private final SessionGuard guard;

	private final ObjectProvider<ClubMembershipSummaryProvider> clubSummaryProvider;

	private final Clock clock;

	private final byte[] secretKey;

	public SessionQrService(
			SessionRepository sessionRepository,
			SessionAttendanceRecordRepository recordRepository,
			SessionGuard guard,
			ObjectProvider<ClubMembershipSummaryProvider> clubSummaryProvider,
			Clock clock,
			@Value("${clubee.attendance.qr-secret:}") String secret) {
		this.sessionRepository = sessionRepository;
		this.recordRepository = recordRepository;
		this.guard = guard;
		this.clubSummaryProvider = clubSummaryProvider;
		this.clock = clock;
		if (secret == null || secret.isBlank()) {
			byte[] generated = new byte[32];
			new SecureRandom().nextBytes(generated);
			this.secretKey = generated;
		}
		else {
			this.secretKey = secret.getBytes(StandardCharsets.UTF_8);
		}
	}

	@Transactional(readOnly = true)
	public AttendanceCodeResponse currentCode(UUID clubId, UUID sessionId, UUID accountId) {
		guard.requireRosterMember(clubId, accountId);
		Session session = sessionRepository.findByIdAndClubId(sessionId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.SESSION_NOT_FOUND));
		guard.requireSessionManager(session, accountId);
		Instant now = Instant.now(clock);
		requireOpenForAttendance(session, now);

		int rotateSeconds = SessionGuard.ATTENDANCE_QR_ROTATE_SECONDS;
		long bucket = now.getEpochSecond() / rotateSeconds;
		String code = generateCode(clubId, sessionId, bucket);
		String payload = "clubee://attendance?type=SESSION&club=" + clubId + "&id=" + sessionId + "&code=" + code;
		Instant expiresAt = Instant.ofEpochSecond((bucket + 1) * rotateSeconds);
		return new AttendanceCodeResponse(null, payload, expiresAt, rotateSeconds);
	}

	@Transactional
	public AttendanceCheckInResponse checkIn(
			UUID clubId, UUID sessionId, UUID accountId, AttendanceCheckInRequest request) {
		guard.requireRosterMember(clubId, accountId);
		Session session = sessionRepository.findByIdAndClubId(sessionId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.SESSION_NOT_FOUND));
		Instant now = Instant.now(clock);
		requireOpenForAttendance(session, now);

		String submitted = request == null ? "" : request.code();
		if (submitted.isEmpty()) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.INVALID_QR_CODE")
				.withFieldError("code", "validation.session.qr.codeRequired");
		}
		verifyCode(clubId, sessionId, submitted, now);

		String clubName = resolveClubName(clubId, accountId);
		AttendanceActivityRefResponse activity = new AttendanceActivityRefResponse("SESSION", session.getId(), session.getTitle());

		Optional<SessionAttendanceRecord> existing = recordRepository.findBySessionIdAndAccountId(sessionId, accountId);
		if (existing.isPresent()) {
			SessionAttendanceRecord record = existing.get();
			return new AttendanceCheckInResponse(
				activity, clubName, null, record.getStatus().name(), record.getRecordedAt(), true);
		}

		AttendanceStatus status = now.isAfter(session.getStartAt())
			? AttendanceStatus.LATE
			: AttendanceStatus.PRESENT;
		SessionAttendanceRecord saved = recordRepository.save(SessionAttendanceRecord.record(
			sessionId, clubId, accountId, status, AttendanceMethod.QR, now, accountId));
		return new AttendanceCheckInResponse(
			activity, clubName, null, saved.getStatus().name(), saved.getRecordedAt(), false);
	}

	private void requireOpenForAttendance(Session session, Instant now) {
		if (session.isCancelled()) {
			throw new BusinessException(ErrorCode.SESSION_CANCELLED);
		}
		if (session.isAttendanceClosed()) {
			throw new BusinessException(ErrorCode.ATTENDANCE_CLOSED);
		}
		Instant opensAt = session.getStartAt().minus(Duration.ofMinutes(SessionGuard.ATTENDANCE_LEAD_MINUTES));
		if (now.isBefore(opensAt)) {
			throw new BusinessException(ErrorCode.ATTENDANCE_NOT_OPEN);
		}
	}

	private void verifyCode(UUID clubId, UUID sessionId, String submitted, Instant now) {
		long bucket = now.getEpochSecond() / SessionGuard.ATTENDANCE_QR_ROTATE_SECONDS;
		if (constantTimeEquals(submitted, generateCode(clubId, sessionId, bucket))
				|| constantTimeEquals(submitted, generateCode(clubId, sessionId, bucket - 1))) {
			return;
		}
		for (int back = 2; back <= EXPIRED_LOOKBACK_BUCKETS; back++) {
			if (constantTimeEquals(submitted, generateCode(clubId, sessionId, bucket - back))) {
				throw new BusinessException(ErrorCode.QR_EXPIRED);
			}
		}
		throw new BusinessException(ErrorCode.INVALID_QR_CODE);
	}

	String generateCode(UUID clubId, UUID sessionId, long bucket) {
		try {
			Mac mac = Mac.getInstance(HMAC_ALGORITHM);
			mac.init(new SecretKeySpec(secretKey, HMAC_ALGORITHM));
			byte[] digest = mac.doFinal((clubId + ":" + sessionId + ":" + bucket).getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest, 0, 8);
		}
		catch (GeneralSecurityException ex) {
			throw new IllegalStateException("Cannot compute QR code HMAC", ex);
		}
	}

	private String resolveClubName(UUID clubId, UUID accountId) {
		ClubMembershipSummaryProvider provider = clubSummaryProvider.getIfAvailable();
		if (provider == null) {
			return "CLB";
		}
		return provider.membershipsOf(accountId).stream()
			.filter(summary -> summary.clubId().equals(clubId))
			.map(ClubMembershipSummary::clubName)
			.findFirst()
			.orElse("CLB");
	}

	private static boolean constantTimeEquals(String a, String b) {
		return MessageDigest.isEqual(
			a.getBytes(StandardCharsets.UTF_8),
			b.getBytes(StandardCharsets.UTF_8));
	}

}
