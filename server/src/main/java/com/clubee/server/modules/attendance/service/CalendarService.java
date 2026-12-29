package com.clubee.server.modules.attendance.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.ClubMembershipSummary;
import com.clubee.server.modules.account.api.ClubMembershipSummaryProvider;
import com.clubee.server.modules.attendance.dto.CalendarClubResponse;
import com.clubee.server.modules.attendance.dto.CalendarItemResponse;
import com.clubee.server.modules.attendance.dto.CalendarResponse;
import com.clubee.server.modules.attendance.entity.RegistrationStatus;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionRegistration;
import com.clubee.server.modules.attendance.repository.SessionRegistrationRepository;
import com.clubee.server.modules.attendance.repository.SessionRepository;
import com.clubee.server.modules.event.api.EventCalendarEntry;
import com.clubee.server.modules.event.api.EventCalendarQuery;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CalendarService {

	private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

	private static final long MAX_DAYS = 62;

	private final SessionRepository sessionRepository;

	private final SessionRegistrationRepository registrationRepository;

	private final MembershipQuery membershipQuery;

	private final ObjectProvider<ClubMembershipSummaryProvider> clubSummaryProvider;

	private final ObjectProvider<EventCalendarQuery> eventCalendarQuery;

	@Transactional(readOnly = true)
	public CalendarResponse myCalendar(UUID accountId, LocalDate from, LocalDate to, UUID clubIdFilter) {
		Map<String, String> errors = new LinkedHashMap<>();
		if (from == null) {
			errors.put("from", "validation.calendar.from.required");
		}
		if (to == null) {
			errors.put("to", "validation.calendar.to.required");
		}
		if (from != null && to != null) {
			long days = ChronoUnit.DAYS.between(from, to) + 1;
			if (days < 1) {
				errors.put("to", "validation.calendar.to.afterFrom");
			}
			else if (days > MAX_DAYS) {
				errors.put("to", "validation.calendar.to.maxDays");
			}
		}
		if (!errors.isEmpty()) {
			BusinessException ex = new BusinessException(ErrorCode.VALIDATION).withDetail("error.calendar.validation");
			errors.forEach(ex::withFieldError);
			throw ex;
		}

		List<MembershipView> rosterMemberships = membershipQuery.findCurrentByAccount(accountId).stream()
			.filter(MembershipView::canAccessClub)
			.toList();

		Map<UUID, UUID> departmentByClub = rosterMemberships.stream()
			.filter(member -> member.mainDepartmentId() != null)
			.collect(Collectors.toMap(MembershipView::clubId, MembershipView::mainDepartmentId, (a, b) -> a));
		Map<UUID, MemberStatus> statusByClub = rosterMemberships.stream()
			.collect(Collectors.toMap(MembershipView::clubId, MembershipView::status, (a, b) -> a));
		Map<UUID, String> clubNames = new LinkedHashMap<>(loadClubNames(accountId));

		Instant rangeStart = from.atStartOfDay(VN_ZONE).toInstant();
		Instant rangeEnd = to.plusDays(1).atStartOfDay(VN_ZONE).toInstant();
		List<Session> sessions = statusByClub.isEmpty()
			? List.of()
			: sessionRepository.findOverlappingInClubs(statusByClub.keySet(), rangeStart, rangeEnd);

		List<UUID> sessionIds = sessions.stream().map(Session::getId).toList();
		Map<UUID, SessionRegistration> regBySession = new HashMap<>();
		if (!sessionIds.isEmpty()) {
			for (SessionRegistration reg : registrationRepository.findActiveBySessionIdsAndAccount(sessionIds, accountId)) {
				regBySession.put(reg.getSessionId(), reg);
			}
		}

		List<CalendarItemResponse> items = new ArrayList<>();
		for (Session session : sessions) {
			if (clubIdFilter != null && !session.getClubId().equals(clubIdFilter)) {
				continue;
			}
			List<String> relations = new ArrayList<>();
			SessionRegistration reg = regBySession.get(session.getId());
			if (reg != null) {
				relations.add(reg.getStatus() == RegistrationStatus.WAITLISTED ? "WAITLISTED" : "REGISTERED");
			}
			else {
				MemberStatus memberStatus = statusByClub.get(session.getClubId());
				boolean inScope = session.getDepartmentId() == null
					|| session.getDepartmentId().equals(departmentByClub.get(session.getClubId()));
				if (inScope && (memberStatus == MemberStatus.ACTIVE || memberStatus == MemberStatus.PROBATION)) {
					relations.add("AUDIENCE");
				}
			}
			if (session.getCreatedBy().equals(accountId)) {
				relations.add("CREATOR");
			}
			if (relations.isEmpty()) {
				continue;
			}
			items.add(new CalendarItemResponse(
				"SESSION",
				session.getId(),
				session.getClubId(),
				clubNames.getOrDefault(session.getClubId(), "CLB"),
				session.getTitle(),
				session.getStartAt(),
				session.getEndAt(),
				session.getLocation(),
				List.copyOf(relations),
				session.isCancelled()));
		}

		Map<UUID, String> clubOptionNames = new LinkedHashMap<>();
		for (UUID id : statusByClub.keySet()) {
			clubOptionNames.put(id, clubNames.getOrDefault(id, "CLB"));
		}

		EventCalendarQuery eventQuery = eventCalendarQuery.getIfAvailable();
		if (eventQuery != null) {
			java.util.Set<UUID> activeClubIds = statusByClub.entrySet().stream()
				.filter(e -> e.getValue() == MemberStatus.ACTIVE || e.getValue() == MemberStatus.PROBATION)
				.map(Map.Entry::getKey)
				.collect(Collectors.toSet());
			for (EventCalendarEntry entry : eventQuery.findMyEvents(accountId, activeClubIds, rangeStart, rangeEnd)) {
				clubOptionNames.putIfAbsent(entry.clubId(), entry.clubName());
				if (clubIdFilter != null && !entry.clubId().equals(clubIdFilter)) {
					continue;
				}
				items.add(new CalendarItemResponse(
					"EVENT",
					entry.id(),
					entry.clubId(),
					clubNames.getOrDefault(entry.clubId(), entry.clubName()),
					entry.title(),
					entry.startAt(),
					entry.endAt(),
					entry.location(),
					entry.relations(),
					entry.cancelled()));
			}
		}

		items.sort(Comparator.comparing(CalendarItemResponse::startAt).thenComparing(CalendarItemResponse::id));

		List<CalendarClubResponse> clubs = clubOptionNames.entrySet().stream()
			.map(e -> new CalendarClubResponse(e.getKey(), e.getValue()))
			.sorted(Comparator.comparing(CalendarClubResponse::name))
			.toList();

		return new CalendarResponse(from, to, List.copyOf(items), clubs);
	}

	private Map<UUID, String> loadClubNames(UUID accountId) {
		ClubMembershipSummaryProvider provider = clubSummaryProvider.getIfAvailable();
		if (provider == null) {
			return Map.of();
		}
		return provider.membershipsOf(accountId).stream()
			.collect(Collectors.toMap(ClubMembershipSummary::clubId, ClubMembershipSummary::clubName, (a, b) -> a));
	}

}
