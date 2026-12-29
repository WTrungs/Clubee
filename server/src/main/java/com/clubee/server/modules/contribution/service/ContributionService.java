package com.clubee.server.modules.contribution.service;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.FieldErrors;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.response.Pages;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.common.text.SearchText;
import com.clubee.server.modules.audit.api.AuditObjectType;
import com.clubee.server.modules.audit.api.AuditRecord;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.contribution.dto.AdjustContributionRequest;
import com.clubee.server.modules.contribution.dto.ContributionMemberPageResponse;
import com.clubee.server.modules.contribution.dto.ContributionMemberRowResponse;
import com.clubee.server.modules.contribution.dto.ContributionRecordResponse;
import com.clubee.server.modules.contribution.dto.ContributionRefResponse;
import com.clubee.server.modules.contribution.dto.ContributionSummaryResponse;
import com.clubee.server.modules.contribution.dto.LeaderboardResponse;
import com.clubee.server.modules.contribution.dto.LeaderboardRowResponse;
import com.clubee.server.modules.contribution.dto.PersonRefResponse;
import com.clubee.server.modules.contribution.dto.SourceTotalResponse;
import com.clubee.server.modules.contribution.entity.ContributionRecord;
import com.clubee.server.modules.contribution.entity.ContributionSource;
import com.clubee.server.modules.contribution.repository.ContributionRecordRepository;
import com.clubee.server.modules.contribution.repository.SourceTotalRow;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.Notifier;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.report.api.ReportPeriodApi;
import com.clubee.server.modules.report.api.ReportPeriodQuery;
import com.clubee.server.modules.report.api.ReportRange;
import java.text.Collator;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ContributionService {

	static final int PAGE_SIZE = 20;

	static final int LEADERBOARD_SIZE = 50;

	static final int REASON_MIN = 5;

	static final int REASON_MAX = 500;

	static final String ADJUST_CONTRIBUTION = "ADJUST_CONTRIBUTION";

	private final ContributionGate gate;

	private final ContributionRecordRepository recordRepository;

	private final MembershipQuery membershipQuery;

	private final ClubQuery clubQuery;

	private final ReportPeriodApi periodApi;

	private final ContributionPeople people;

	private final AuditTrail auditTrail;

	private final Notifier notifier;

	private final Clock clock;

	@Transactional
	public ContributionRecordResponse adjust(UUID clubId, UUID accountId, AdjustContributionRequest request) {
		ContributionViewer viewer = gate.enter(clubId, accountId);
		ContributionGate.require(viewer, Permission.KPI_02, "error.contribution.forbidden.adjust");
		ContributionGate.requireActive(viewer);
		FieldErrors errors = new FieldErrors();
		Optional<UUID> target = QueryParams.uuid(request.userId())
			.filter(id -> membershipQuery.findCurrent(clubId, id).filter(MembershipView::canAccessClub).isPresent());
		errors.addIf(target.isEmpty(), "userId", "validation.contribution.adjust.userId");
		Optional<Integer> points = RuleInputs.points(request.points()).filter(value -> value != 0);
		errors.addIf(points.isEmpty(), "points", "validation.contribution.adjust.points");
		String reason = request.reason() == null ? "" : request.reason().strip();
		int length = reason.codePointCount(0, reason.length());
		errors.addIf(length < REASON_MIN || length > REASON_MAX, "reason", "validation.contribution.adjust.reason");
		errors.throwIfAny();
		ContributionRecord record = recordRepository.save(ContributionRecord.manual(clubId, target.orElseThrow(),
			points.orElseThrow(), reason, accountId, Instant.now(clock)));
		Map<UUID, PersonRefResponse> names = people.of(List.of(record.getAccountId(), accountId));
		Map<String, Object> after = new LinkedHashMap<>();
		after.put("userId", record.getAccountId().toString());
		after.put("points", record.getPoints());
		auditTrail.record(new AuditRecord(clubId, accountId, ADJUST_CONTRIBUTION, AuditObjectType.CONTRIBUTION,
			record.getId().toString(), names.get(record.getAccountId()).fullName(), null, after, reason));
		int adjusted = record.getPoints();
		notifier.notify(List.of(record.getAccountId()), new Notice(clubId, NotificationCategory.MEMBERSHIP,
			"Bạn được " + (adjusted > 0 ? "cộng" : "trừ") + " " + Math.abs(adjusted) + " điểm đóng góp",
			"Lý do: " + reason, NotificationTarget.contribution(clubId), accountId));
		return toResponse(record, names);
	}

	@Transactional(readOnly = true)
	public ContributionSummaryResponse mine(UUID accountId, String clubId, ReportPeriodQuery query) {
		ContributionViewer viewer = gate.enter(clubId, accountId);
		return summaryOf(viewer.clubId(), accountId, periodApi.resolve(viewer.clubId(), query));
	}

	@Transactional(readOnly = true)
	public ContributionMemberPageResponse members(UUID clubId, UUID accountId, ReportPeriodQuery query, String q,
		int page) {
		ContributionViewer viewer = gate.enter(clubId, accountId);
		ContributionGate.require(viewer, Permission.KPI_03, "error.contribution.forbidden.view");
		ReportRange range = periodApi.resolve(clubId, query);
		String keyword = SearchText.normalize(q);
		List<MemberTotal> rows = rowsOf(clubId, range).stream()
			.filter(row -> keyword.isEmpty() || SearchText.normalize(row.person().fullName()).contains(keyword))
			.toList();
		PageResponse<ContributionMemberRowResponse> slice = Pages.slice(rows, page, PAGE_SIZE, PAGE_SIZE,
			MemberTotal::toResponse);
		return new ContributionMemberPageResponse(slice.content(), slice.page(), slice.size(), slice.totalElements(),
			slice.totalPages(), range);
	}

	@Transactional(readOnly = true)
	public ContributionSummaryResponse member(UUID clubId, UUID accountId, String userId, ReportPeriodQuery query) {
		ContributionViewer viewer = gate.enter(clubId, accountId);
		ContributionGate.require(viewer, Permission.KPI_03, "error.contribution.forbidden.view");
		UUID memberId = QueryParams.uuid(userId)
			.filter(id -> membershipQuery.hasJoined(clubId, id))
			.orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND)
				.withDetail("error.contribution.memberNotFound"));
		return summaryOf(clubId, memberId, periodApi.resolve(clubId, query));
	}

	@Transactional(readOnly = true)
	public LeaderboardResponse leaderboard(UUID clubId, UUID accountId, ReportPeriodQuery query) {
		ContributionViewer viewer = gate.enter(clubId, accountId);
		if (!seesLeaderboard(viewer, clubId)) {
			throw new BusinessException(ErrorCode.LEADERBOARD_DISABLED);
		}
		ReportRange range = periodApi.resolve(clubId, query);
		List<RankedMember> ranked = ranked(rowsOf(clubId, range));
		List<LeaderboardRowResponse> rows = ranked.stream()
			.limit(LEADERBOARD_SIZE)
			.map(row -> row.toResponse(accountId))
			.toList();
		LeaderboardRowResponse me = ranked.stream()
			.filter(row -> row.member().person().id().equals(accountId))
			.findFirst()
			.map(row -> row.toResponse(accountId))
			.orElse(null);
		return new LeaderboardResponse(range, rows, me);
	}

	@Transactional(readOnly = true)
	public boolean canViewLeaderboard(UUID clubId, UUID accountId) {
		return seesLeaderboard(gate.enter(clubId, accountId), clubId);
	}

	private boolean seesLeaderboard(ContributionViewer viewer, UUID clubId) {
		return viewer.has(Permission.KPI_03) || clubQuery.contributionLeaderboardEnabled(clubId);
	}

	List<MemberTotal> rowsOf(UUID clubId, ReportRange range) {
		List<UUID> roster = membershipQuery.findByStatuses(clubId, MemberStatus.ROSTER).stream()
			.map(MembershipView::accountId)
			.distinct()
			.toList();
		Map<UUID, List<SourceTotalRow>> totals = recordRepository.totalsOf(clubId, startOf(range), endOf(range))
			.stream()
			.collect(Collectors.groupingBy(SourceTotalRow::accountId));
		Map<UUID, PersonRefResponse> names = people.of(roster);
		Collator collator = ContributionPeople.nameOrder();
		return roster.stream()
			.map(id -> {
				List<SourceTotalResponse> bySource = ordered(totals.getOrDefault(id, List.of()).stream()
					.map(row -> new SourceTotalResponse(row.source(), row.points(), row.count())));
				return new MemberTotal(names.get(id), bySource.stream().mapToLong(SourceTotalResponse::points).sum(),
					bySource);
			})
			.sorted(Comparator.comparingLong(MemberTotal::total).reversed()
				.thenComparing(row -> row.person().fullName(), collator)
				.thenComparing(row -> row.person().id()))
			.toList();
	}

	static List<RankedMember> ranked(List<MemberTotal> rows) {
		List<RankedMember> ranked = new ArrayList<>(rows.size());
		int rank = 0;
		for (int index = 0; index < rows.size(); index++) {
			if (index == 0 || rows.get(index).total() != rows.get(index - 1).total()) {
				rank = index + 1;
			}
			ranked.add(new RankedMember(rank, rows.get(index)));
		}
		return ranked;
	}

	static Instant startOf(ReportRange range) {
		return range.from().atStartOfDay(ClockConfig.ZONE).toInstant();
	}

	static Instant endOf(ReportRange range) {
		return range.to().plusDays(1).atStartOfDay(ClockConfig.ZONE).toInstant();
	}

	private ContributionSummaryResponse summaryOf(UUID clubId, UUID memberId, ReportRange range) {
		List<ContributionRecord> records = recordRepository
			.findByClubIdAndAccountIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThanOrderByRecordedAtDescIdDesc(
				clubId, memberId, startOf(range), endOf(range));
		Map<UUID, PersonRefResponse> names = people.of(Stream.concat(Stream.of(memberId),
			records.stream().map(ContributionRecord::getAdjustedBy)).toList());
		List<SourceTotalResponse> bySource = ordered(records.stream()
			.collect(Collectors.groupingBy(ContributionRecord::getSource))
			.entrySet().stream()
			.map(entry -> new SourceTotalResponse(entry.getKey(),
				entry.getValue().stream().mapToLong(ContributionRecord::getPoints).sum(), entry.getValue().size())));
		return new ContributionSummaryResponse(names.get(memberId), range,
			records.stream().mapToLong(ContributionRecord::getPoints).sum(), bySource,
			records.stream().map(record -> toResponse(record, names)).toList());
	}

	private static List<SourceTotalResponse> ordered(Stream<SourceTotalResponse> totals) {
		return totals.sorted(Comparator.comparing(SourceTotalResponse::source, Comparator.comparingInt(
			ContributionSource::ordinal))).toList();
	}

	static ContributionRecordResponse toResponse(ContributionRecord record, Map<UUID, PersonRefResponse> names) {
		ContributionRefResponse ref = record.getRefType() == null ? null
			: new ContributionRefResponse(record.getRefType(), record.getRefId());
		return new ContributionRecordResponse(record.getId(), names.get(record.getAccountId()), record.getSource(),
			ref, record.getRefLabel(), record.getDetail(), record.getPoints(), record.getRecordedAt(),
			record.getAdjustedBy() == null ? null : names.get(record.getAdjustedBy()), record.getReason());
	}

}
