package com.clubee.server.modules.club.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.club.dto.ClubSettingsResponse;
import com.clubee.server.modules.club.dto.UpdateClubSettingsRequest;
import com.clubee.server.modules.club.entity.ClubSettings;
import com.clubee.server.modules.club.repository.ClubSettingsRepository;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.PermissionKey;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ClubSettingsService {

	private final ClubSettingsRepository settingsRepository;

	private final ClubGuard clubGuard;

	private final PersonRefs personRefs;

	private final ClubAccess clubAccess;

	private final Validator validator;

	private final Clock clock;

	@Transactional(readOnly = true)
	public ClubSettingsResponse get(UUID clubId, UUID accountId) {
		clubGuard.read(clubId, accountId);
		requireConfigure(clubId, accountId, "error.club.forbidden.settingsView");
		return response(find(clubId));
	}

	@Transactional
	public ClubSettingsResponse update(UUID clubId, UUID accountId, UpdateClubSettingsRequest request) {
		clubGuard.write(clubId, accountId);
		requireConfigure(clubId, accountId, "error.club.forbidden.settingsUpdate");
		ClubSettings settings = find(clubId);
		ClubGuard.requireVersion(request.version(), settings.getVersion(), "error.club.version.settings");
		Set<ConstraintViolation<UpdateClubSettingsRequest>> violations = validator.validate(request);
		if (!violations.isEmpty()) {
			throw new ConstraintViolationException(violations);
		}
		if (settings.change(request.toValues(), accountId, Instant.now(clock))) {
			settings = settingsRepository.saveAndFlush(settings);
		}
		return response(settings);
	}

	private void requireConfigure(UUID clubId, UUID accountId, String detailKey) {
		if (!clubAccess.accessOf(clubId, accountId).can(PermissionKey.CONFIGURE_CLUB)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail(detailKey);
		}
	}

	private ClubSettings find(UUID clubId) {
		return settingsRepository.findByClubId(clubId)
			.orElseThrow(() -> new IllegalStateException("Club settings missing"));
	}

	private ClubSettingsResponse response(ClubSettings settings) {
		return ClubSettingsResponse.from(settings,
			settings.getUpdatedBy() == null ? null : personRefs.of(settings.getUpdatedBy()));
	}

}
