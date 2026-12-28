package com.clubee.server.modules.roster.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.response.Pages;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.common.text.SearchText;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.ClubDepartment;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.roster.dto.BacklogCandidateResponse;
import com.clubee.server.modules.roster.dto.BacklogFilter;
import com.clubee.server.modules.roster.dto.BacklogItemResponse;
import com.clubee.server.modules.roster.dto.PersonRefResponse;
import com.clubee.server.modules.roster.entity.BacklogItem;
import com.clubee.server.modules.roster.entity.BacklogKind;
import com.clubee.server.modules.roster.entity.BacklogStatus;
import com.clubee.server.modules.roster.repository.BacklogItemRepository;
import java.text.Collator;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BacklogQueryService {

	private static final int DEFAULT_SIZE = 50;

	private final RosterGate gate;

	private final BacklogItemRepository items;

	private final BacklogContexts contexts;

	private final BacklogViews views;

	private final BacklogCandidates candidates;

	private final RosterPeople people;

	private final MembershipQuery memberships;

	private final DepartmentQuery departments;

	@Transactional(readOnly = true)
	public PageResponse<BacklogItemResponse> list(String clubId, UUID accountId, BacklogFilter filter, int page,
		int size) {
		RosterViewer viewer = gate.enter(clubId, accountId);
		requireBoard(viewer);
		BacklogStatus status = parse(BacklogStatus.values(), filter.status());
		BacklogKind kind = parse(BacklogKind.values(), filter.kind());
		List<BacklogItem> asked = items.findByClubId(viewer.clubId()).stream()
			.filter(item -> kind == null || item.getKind() == kind)
			.filter(item -> filter.formerMemberId() == null
				|| item.getFormerMemberId().toString().equalsIgnoreCase(filter.formerMemberId().strip()))
			.toList();
		BacklogContext context = contexts.load(viewer.clubId(), asked);
		PageResponse<BacklogItem> slice = Pages.slice(asked.stream()
			.filter(item -> status == null || context.isOpen(item) == (status == BacklogStatus.OPEN))
			.sorted(order(context))
			.toList(), page, size, DEFAULT_SIZE, Function.identity());
		return new PageResponse<>(views.toResponses(viewer, slice.content(), context), slice.page(), slice.size(),
			slice.totalElements(), slice.totalPages());
	}

	@Transactional(readOnly = true)
	public List<BacklogCandidateResponse> candidates(String clubId, UUID accountId, String itemId, String keyword) {
		RosterViewer viewer = gate.enter(clubId, accountId);
		requireBoard(viewer);
		BacklogItem item = require(viewer, itemId);
		Map<UUID, PersonRefResponse> names = people
			.of(candidates.of(item, contexts.load(viewer.clubId(), List.of(item))));
		Map<UUID, String> departmentNames = departments.findAll(viewer.clubId()).stream()
			.collect(Collectors.toMap(ClubDepartment::id, ClubDepartment::name));
		Map<UUID, UUID> departmentOf = memberships.findRosterByClub(viewer.clubId()).stream()
			.filter(member -> member.mainDepartmentId() != null)
			.collect(Collectors.toMap(MembershipView::accountId, MembershipView::mainDepartmentId));
		String wanted = SearchText.normalize(keyword);
		return names.values().stream()
			.filter(person -> SearchText.normalize(person.fullName()).contains(wanted))
			.sorted(Comparator.comparing(PersonRefResponse::fullName, vietnamese())
				.thenComparing(PersonRefResponse::id))
			.map(person -> new BacklogCandidateResponse(person.id(), person.fullName(),
				departmentOf.containsKey(person.id()) ? departmentNames.get(departmentOf.get(person.id())) : null))
			.toList();
	}

	static void requireBoard(RosterViewer viewer) {
		RosterGate.require(viewer, Permission.MEM_09, "error.backlog.forbidden");
	}

	BacklogItem require(RosterViewer viewer, String itemId) {
		return QueryParams.uuid(itemId)
			.flatMap(id -> items.findByIdAndClubId(id, viewer.clubId()))
			.orElseThrow(() -> new BusinessException(ErrorCode.BACKLOG_NOT_FOUND));
	}

	private static Comparator<BacklogItem> order(BacklogContext context) {
		return Comparator
			.comparing((BacklogItem item) -> context.person(item.getFormerMemberId()).fullName(), vietnamese())
			.thenComparing(BacklogItem::getFormerMemberId)
			.thenComparing(BacklogItem::getKind)
			.thenComparing(BacklogItem::getCreatedAt)
			.thenComparing(BacklogItem::getId);
	}

	private static Collator vietnamese() {
		return Collator.getInstance(Locale.of("vi"));
	}

	private static <E extends Enum<E>> E parse(E[] values, String value) {
		if (value == null) {
			return null;
		}
		return Arrays.stream(values)
			.filter(candidate -> candidate.name().equals(value))
			.findFirst()
			.orElseThrow(() -> new BusinessException(ErrorCode.VALIDATION).withDetail("error.backlog.filter"));
	}

}
