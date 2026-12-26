package com.clubee.server.modules.term.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.term.api.TermPreparationContext;
import com.clubee.server.modules.term.api.TermPreparationContext.PreparationDepartment;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.dto.CreateTermRequest;
import com.clubee.server.modules.term.dto.DepartmentPlanEntryRequest;
import com.clubee.server.modules.term.dto.DepartmentPlanEntryResponse;
import com.clubee.server.modules.term.dto.TermDetailResponse;
import com.clubee.server.modules.term.dto.UpdateTermRequest;
import com.clubee.server.modules.term.entity.DepartmentPlanEntry;
import com.clubee.server.modules.term.entity.Term;
import com.clubee.server.modules.term.repository.TermRepository;
import java.text.Collator;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TermPreparationService {

	private final TermRepository terms;
	private final MembershipQuery memberships;
	private final ObjectProvider<TermPreparationContext> context;
	private final AccountDirectory accounts;
	private final ClubMutationLock locks;
	private final Clock clock;

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public TermDetailResponse detail(UUID clubId, UUID termId, UUID viewerId) {
		requireMember(clubId, viewerId);
		Term term = find(clubId, termId);
		if (term.getStatus() != TermStatus.PREPARING) {
			throw new BusinessException(ErrorCode.TERM_DETAILS_UNAVAILABLE);
		}
		return response(term, viewerId, context.getObject().departments(clubId));
	}

	@Transactional
	public TermDetailResponse create(UUID clubId, UUID actorId, CreateTermRequest request) {
		requireWrite(clubId, actorId);
		if (terms.findByClubIdAndStatusIn(clubId, List.of(TermStatus.PREPARING)).isPresent()) {
			throw new BusinessException(ErrorCode.TERM_PREPARING_EXISTS);
		}
		if (terms.findByClubIdAndStatusIn(clubId, TermStatus.CURRENT)
			.filter(term -> term.getStatus() == TermStatus.RUNNING).isEmpty()) {
			throw new BusinessException(ErrorCode.NO_RUNNING_TERM);
		}
		var dates = validateDetails(clubId, null, request.name(), request.startOn(), request.endOn());
		var departments = context.getObject().departments(clubId);
		var plan = active(departments).stream().map(department -> DepartmentPlanEntry.kept(department.id())).toList();
		Term term = Term.of(clubId, request.name(), dates.get(0), dates.get(1), TermStatus.PREPARING, actorId);
		term.prepare(term.getName(), term.getStartOn(), term.getEndOn(), plan);
		return response(terms.saveAndFlush(term), actorId, departments);
	}

	@Transactional
	public TermDetailResponse update(UUID clubId, UUID termId, UUID actorId, UpdateTermRequest request) {
		locks.acquire(clubId);
		requireMember(clubId, actorId);
		Term term = find(clubId, termId);
		if (!context.getObject().canManage(clubId, actorId)) throw new BusinessException(ErrorCode.FORBIDDEN);
		if (!Objects.equals(request.version(), term.getVersion())) throw new BusinessException(ErrorCode.VERSION_CONFLICT);
		if (term.getStatus() != TermStatus.PREPARING) throw new BusinessException(ErrorCode.TERM_NOT_EDITABLE);
		String name = request.name() == null ? term.getName() : request.name();
		String startOn = request.startOn() == null ? term.getStartOn().toString() : request.startOn();
		String endOn = request.endOn() == null ? term.getEndOn().toString() : request.endOn();
		boolean detailsChanged = request.name() != null || request.startOn() != null || request.endOn() != null;
		var dates = detailsChanged ? validateDetails(clubId, termId, name, startOn, endOn)
			: List.of(term.getStartOn(), term.getEndOn());
		var departments = context.getObject().departments(clubId);
		var plan = request.departmentPlan() == null ? term.getDepartmentPlan()
			: planFromRequest(term, request.departmentPlan(), departments);
		term.prepare(name, dates.get(0), dates.get(1), plan);
		return response(terms.saveAndFlush(term), actorId, departments);
	}

	private void requireMember(UUID clubId, UUID accountId) {
		memberships.findCurrent(clubId, accountId).filter(MembershipView::canAccessClub)
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_A_MEMBER));
	}

	private void requireWrite(UUID clubId, UUID actorId) {
		locks.acquire(clubId);
		requireMember(clubId, actorId);
		if (!context.getObject().canManage(clubId, actorId)) throw new BusinessException(ErrorCode.FORBIDDEN);
	}

	private Term find(UUID clubId, UUID termId) {
		return terms.findByIdAndClubId(termId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.TERM_NOT_FOUND));
	}

	private List<LocalDate> validateDetails(UUID clubId, UUID exceptId, String name, String startOn, String endOn) {
		BusinessException error = new BusinessException(ErrorCode.VALIDATION);
		if (name == null || name.length() < 3 || name.length() > 80) {
			error.withFieldError("name", "validation.term.name.size");
		} else if (terms.findByClubIdOrderByStartOnDesc(clubId).stream()
			.anyMatch(term -> !term.getId().equals(exceptId) && term.getName().equalsIgnoreCase(name))) {
			error.withFieldError("name", "validation.term.name.taken");
		}
		LocalDate start = date(startOn);
		LocalDate end = date(endOn);
		if (start == null) error.withFieldError("startOn", "validation.term.startOn");
		if (end == null) error.withFieldError("endOn", "validation.term.endOn");
		else if (start != null && !end.isAfter(start)) error.withFieldError("endOn", "validation.term.endOn.afterStart");
		else if (!end.isAfter(LocalDate.now(clock))) error.withFieldError("endOn", "validation.term.endOn.future");
		if (!error.getFieldErrorKeys().isEmpty()) throw error;
		return List.of(start, end);
	}

	private static LocalDate date(String value) {
		if (value == null || !value.matches("\\d{4}-\\d{2}-\\d{2}")) return null;
		try {
			return LocalDate.parse(value);
		} catch (DateTimeParseException ex) {
			return null;
		}
	}

	private static List<DepartmentPlanEntry> planFromRequest(Term term, List<DepartmentPlanEntryRequest> rows,
		List<PreparationDepartment> departments) {
		BusinessException error = new BusinessException(ErrorCode.VALIDATION);
		if (rows.size() > 50) throw error.withFieldError("departmentPlan", "validation.term.plan.size");
		Map<UUID, PreparationDepartment> known = new HashMap<>();
		departments.forEach(department -> known.put(department.id(), department));
		Set<String> ownNewIds = new HashSet<>();
		term.getDepartmentPlan().stream().filter(entry -> entry.departmentId() == null)
			.forEach(entry -> ownNewIds.add(entry.id()));
		Set<UUID> seen = new HashSet<>();
		Set<String> usedIds = new HashSet<>();
		List<DepartmentPlanEntry> plan = new ArrayList<>();
		Map<String, Integer> rowOf = new HashMap<>();
		for (int index = 0; index < rows.size(); index++) {
			var row = rows.get(index);
			String at = "departmentPlan[" + index + "]";
			if (row == null) {
				error.withFieldError(at, "validation.term.plan.row");
				continue;
			}
			var department = known.get(row.departmentId());
			if (row.departmentId() != null && department == null) {
				error.withFieldError(at + ".departmentId", "validation.term.plan.department");
				continue;
			}
			if (department != null && !department.active()) continue;
			if (department != null && !seen.add(department.id())) {
				error.withFieldError(at + ".departmentId", "validation.term.plan.duplicateDepartment");
				continue;
			}
			if (row.dropped() == null) error.withFieldError(at + ".dropped", "validation.term.plan.dropped");
			if (Boolean.TRUE.equals(row.dropped())) {
				if (department == null) continue;
				if (department.memberCount() > 0) error.withFieldError(at + ".dropped", "validation.term.plan.notEmpty");
				plan.add(new DepartmentPlanEntry("pe-" + department.id(), department.id(), null, null, true));
				continue;
			}
			if (row.name().length() < 2 || row.name().length() > 80) error.withFieldError(at + ".name", "validation.term.plan.name");
			if (row.description().length() > 500) error.withFieldError(at + ".description", "validation.term.plan.description");
			String id = department != null ? "pe-" + department.id()
				: ownNewIds.contains(row.id()) && !usedIds.contains(row.id()) ? row.id() : UUID.randomUUID().toString();
			usedIds.add(id);
			var entry = new DepartmentPlanEntry(id, row.departmentId(),
				department != null && row.name().equals(department.name()) ? null : row.name(),
				department != null && row.description().equals(department.description()) ? null : row.description(), false);
			plan.add(entry);
			rowOf.put(id, index);
		}
		Set<String> names = new HashSet<>();
		var resolved = resolvedPlan(plan, departments);
		resolved.stream().filter(entry -> !entry.dropped() && !rowOf.containsKey(entry.id()))
			.forEach(entry -> names.add(entry.name().toLowerCase(Locale.ROOT)));
		for (var entry : resolved) {
			Integer row = rowOf.get(entry.id());
			if (entry.dropped() || row == null) continue;
			if (!names.add(entry.name().toLowerCase(Locale.ROOT))) {
				error.withFieldError("departmentPlan[" + row + "].name", "validation.term.plan.duplicateName");
			}
		}
		if (!error.getFieldErrorKeys().isEmpty()) throw error;
		return plan;
	}

	private static List<PreparationDepartment> active(List<PreparationDepartment> departments) {
		return departments.stream().filter(PreparationDepartment::active)
			.sorted(Comparator.comparing(PreparationDepartment::name, Collator.getInstance(Locale.of("vi")))
				.thenComparing(PreparationDepartment::id)).toList();
	}

	private static List<DepartmentPlanEntryResponse> resolvedPlan(List<DepartmentPlanEntry> plan,
		List<PreparationDepartment> departments) {
		Map<UUID, PreparationDepartment> active = new LinkedHashMap<>();
		active(departments).forEach(department -> active.put(department.id(), department));
		List<DepartmentPlanEntry> entries = new ArrayList<>();
		Set<UUID> planned = new HashSet<>();
		for (var entry : plan) {
			if (entry.departmentId() == null || active.containsKey(entry.departmentId())) {
				entries.add(entry);
				planned.add(entry.departmentId());
			}
		}
		active.values().stream().filter(department -> !planned.contains(department.id()))
			.forEach(department -> entries.add(DepartmentPlanEntry.kept(department.id())));
		return entries.stream().map(entry -> {
			var department = active.get(entry.departmentId());
			int count = department == null ? 0 : department.memberCount();
			String name = entry.name() != null ? entry.name() : department == null ? "" : department.name();
			String description = entry.description() != null ? entry.description()
				: department == null ? "" : department.description();
			String blocked = count == 0 ? null : "Ban " + department.name() + " còn " + count
				+ " thành viên có ban chính là ban này nên chưa bỏ được; chuyển họ sang ban khác ở trang Cơ cấu.";
			return new DepartmentPlanEntryResponse(entry.id(), entry.departmentId(), name, description,
				entry.dropped(), department == null ? null : department.name(), count, blocked);
		}).toList();
	}

	private TermDetailResponse response(Term term, UUID viewerId, List<PreparationDepartment> departments) {
		var person = accounts.namesOf(List.of(term.getCreatedBy())).get(term.getCreatedBy());
		if (person == null) person = new PersonName(term.getCreatedBy(), "Người dùng không còn tồn tại");
		return new TermDetailResponse(term.getId(), term.getName(), term.getStartOn(), term.getEndOn(),
			term.getStatus(), term.getCreatedAt(), person, null, resolvedPlan(term.getDepartmentPlan(), departments),
			null, null, List.of(), null, context.getObject().canManage(term.getClubId(), viewerId) ? List.of("EDIT") : List.of(),
			term.getVersion());
	}

	public List<DepartmentPlanEntryResponse> plan(Term term) {
		return resolvedPlan(term.getDepartmentPlan(), context.getObject().departments(term.getClubId()));
	}

}
