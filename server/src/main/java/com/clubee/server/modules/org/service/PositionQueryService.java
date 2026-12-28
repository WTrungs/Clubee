package com.clubee.server.modules.org.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.org.api.ClubPermissionQuery;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.api.EventRoleHolderQuery;
import com.clubee.server.modules.org.dto.PositionResponse;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.api.TermView;
import java.text.Normalizer;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PositionQueryService {
	private final PositionAssignmentRepository positions;
	private final ClubRoleRepository roles;
	private final MembershipQuery memberships;
	private final ClubPermissionQuery permissions;
	private final PermissionAuthority authority;
	private final RoleHolderService holders;
	private final TermApi terms;
	private final EventRoleHolderQuery events;
	private final com.clubee.server.modules.org.api.RecruitmentRoleSource recruitment;
	private final PositionSnapshots snapshots;
	private final Clock clock;
	private final com.clubee.server.modules.org.repository.DepartmentRepository departments;

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public PageResponse<PositionResponse> list(UUID clubId, UUID actorId, UUID roleId, UUID termId, String scopeType, UUID scopeId,
			UUID userId, String q, String holding, int page, int size) {
		requireMember(clubId, actorId);
		var selectedRole = roleId == null ? null : roles.findByClubIdAndIdIn(clubId, List.of(roleId)).stream().findFirst()
			.orElseThrow(() -> new BusinessException(ErrorCode.ROLE_NOT_FOUND));
		boolean ownOnly = false;
		if (roleId != null) {
			var grants = permissions.permissionsOf(clubId, actorId);
			if (grants.status() == ClubPermissionResult.Status.INCONSISTENT_DATA) throw new BusinessException(ErrorCode.FORBIDDEN);
			ownOnly = !grants.roleIdsByPermission().containsKey("ORG-04");
		}
		final boolean restrictToSelf = ownOnly;
		if (!Set.of("CURRENT", "ENDED", "ALL").contains(holding)) throw new BusinessException(ErrorCode.VALIDATION);
		if (scopeType != null) {
			try { ScopeType.valueOf(scopeType); } catch (IllegalArgumentException error) { throw new BusinessException(ErrorCode.VALIDATION); }
		}
		Optional<TermView> term = termId == null ? terms.findCurrent(clubId) : Optional.of(terms.findById(clubId, termId).orElseThrow(() -> new BusinessException(ErrorCode.TERM_NOT_FOUND)));
		if (term.isPresent() && term.get().status() == TermStatus.PREPARING) throw new BusinessException(ErrorCode.VALIDATION);
		boolean historical = term.isPresent() && term.get().status() == TermStatus.CLOSED;
		var stored = positions.findByClubId(clubId).stream()
			.filter(position -> roleId == null || roleId.equals(position.getClubRoleId()))
			.filter(position -> !restrictToSelf || actorId.equals(position.getAccountId())).toList();
		if (term.isPresent() && stored.stream().anyMatch(position -> position.getRole().isStanding() && position.getTermId() == null
				&& (position.getEndOn() == null || !position.getEndOn().isBefore(term.get().startOn()))
				&& !position.getStartOn().isAfter(term.get().endOn())
				&& (userId == null || userId.equals(position.getAccountId())) && (scopeId == null || scopeId.equals(position.getScopeId()))
				&& (scopeType == null || scopeType.equals(position.getScopeType().name())))) throw new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT);
		var rows = stored.stream()
			.filter(position -> (scopeType == null || position.getScopeType().name().equals(scopeType)) && (scopeId == null || scopeId.equals(position.getScopeId()))
				&& (userId == null || userId.equals(position.getAccountId())))
			.filter(position -> position.getRole().isStanding() ? term.isPresent() && term.get().id().equals(position.getTermId()) : !historical)
			.filter(position -> position.getRole() == com.clubee.server.modules.org.api.PositionRole.EVENT_CUSTOM
				|| position.getRevokedOn() == null || !position.getRevokedOn().isBefore(position.getStartOn()))
			.filter(position -> historical || "ALL".equals(holding) || ("CURRENT".equals(holding) != "ENDED".equals(status(position))))
			.map(position -> response(position, actorId, historical))
			.filter(dto -> q == null || normalize(dto.holder().fullName() + " " + dto.scope().name()).contains(normalize(q)))
			.sorted(Comparator.comparingInt((PositionResponse dto) -> dto.roleRef().level()).thenComparing(dto -> dto.scope().name()).thenComparing(PositionResponse::startOn).thenComparing(PositionResponse::id)).toList();
		if (!historical && !"ENDED".equals(holding) && (scopeType == null || "EVENT".equals(scopeType) || "SUBCOMMITTEE".equals(scopeType))) {
			for (var holder : events.findByClub(clubId)) {
				if ((selectedRole != null && selectedRole.getTemplateKey() != holder.role())
					|| (restrictToSelf && !actorId.equals(holder.accountId()))) continue;
				UUID holderScope = holder.subcommitteeId() == null ? holder.eventId() : holder.subcommitteeId();
				String type = holder.subcommitteeId() == null ? "EVENT" : "SUBCOMMITTEE";
				if ((scopeType == null || scopeType.equals(type)) && (scopeId == null || scopeId.equals(holderScope)) && (userId == null || userId.equals(holder.accountId()))
						&& stored.stream().noneMatch(row -> row.getRevokedAt() == null && row.getRole() == holder.role() && row.getAccountId().equals(holder.accountId()) && row.getScopeId().equals(holderScope))) {
					throw new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT);
				}
			}
		}
		return page(rows, page, size);
	}

	PositionResponse response(PositionAssignment position, UUID viewerId, boolean historical) {
		ClubRole role = roles.findByClubIdAndIdIn(position.getClubId(), List.of(position.getClubRoleId())).stream().findFirst()
			.orElseThrow(() -> new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT));
		String status = status(position);
		if (!"ENDED".equals(status) && role.getArchivedAt() != null) throw new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT);
		var snapshot = historical || "ENDED".equals(lifecycleStatus(position)) ? snapshots.historical(position) : snapshots.current(position, role);
		var term = position.getTermId() == null ? Optional.<TermView>empty() : terms.findById(position.getClubId(), position.getTermId());
		boolean until = "ACTIVE".equals(status) && position.getRevokedOn() == null && term.isPresent()
			&& LocalDate.now(clock).isAfter(term.get().endOn()) && position.getEndOn().equals(term.get().endOn());
		var grants = permissions.permissionsOf(position.getClubId(), viewerId);
		boolean seesReason = grants.status() == ClubPermissionResult.Status.RESOLVED && grants.roleIdsByPermission().containsKey("ORG-03");
		return new PositionResponse(position.getId(), position.getRole(), snapshot.role(), snapshot.scope(), snapshot.holder(), position.getStartOn(),
			position.getRevokedOn() == null ? position.getEndOn() : position.getRevokedOn(), status, until,
			position.getRevokedAt() == null ? null : position.getRevokedAt().atZone(clock.getZone()).toLocalDate(),
			seesReason ? position.getRevokeReason() : null, snapshot.assignedBy(),
			!historical && canRevoke(position, viewerId) ? List.of("REVOKE") : List.of(), position.getVersion());
	}

	String status(PositionAssignment position) {
		String status = lifecycleStatus(position);
		if ("ENDED".equals(status)) return status;
		var role = roles.findByClubIdAndIdIn(position.getClubId(), List.of(position.getClubRoleId())).stream().findFirst()
			.orElseThrow(() -> new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT));
		LocalDate day = LocalDate.now(clock);
		if (role.getValidUntil() != null && role.getValidUntil().isBefore(day)) return "ENDED";
		if (role.getValidFrom() != null && role.getValidFrom().isAfter(day)) return "UPCOMING";
		return status;
	}

	String lifecycleStatus(PositionAssignment position) {
		LocalDate today = LocalDate.now(clock);
        if (position.getRole() == com.clubee.server.modules.org.api.PositionRole.JUDGE) {
            if (!RecruitmentPositionPeriod.listed(position, today) || !recruitment.assigned(position.getClubId(), position.getScopeId(), position.getAccountId())
                    || memberships.findCurrent(position.getClubId(), position.getAccountId()).map(member -> member.status() != MemberStatus.ACTIVE).orElse(true)) return "ENDED";
            return position.getStartOn().isAfter(today) ? "UPCOMING" : "ACTIVE";
        }
		if (position.getRole() == com.clubee.server.modules.org.api.PositionRole.EVENT_CUSTOM) {
			if (position.getEndOn() == null || position.getEndOn().isBefore(position.getStartOn())) throw new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT);
			if (position.getEndOn().isBefore(today) || position.getRevokedOn() != null && (position.getRevokedOn().isBefore(today) || position.getRevokedOn().isBefore(position.getStartOn()))
				|| !events.eligibleAccounts(position.getClubId(), position.getScopeType().name(), position.getScopeId()).contains(position.getAccountId())) return "ENDED";
			return position.getStartOn().isAfter(today) ? "UPCOMING" : "ACTIVE";
		}
		if (!position.getRole().isStanding()) return position.getRevokedAt() == null && events.findByClub(position.getClubId()).stream()
			.anyMatch(holder -> holder.role() == position.getRole() && holder.accountId().equals(position.getAccountId())
				&& position.getScopeId().equals(holder.subcommitteeId() == null ? holder.eventId() : holder.subcommitteeId())) ? "ACTIVE" : "ENDED";
		var term = position.getTermId() == null ? Optional.<TermView>empty() : terms.findById(position.getClubId(), position.getTermId());
		if (term.isEmpty()) throw new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT);
		if (term.get().status() == TermStatus.CLOSED || position.getRevokedOn() != null && (position.getRevokedOn().isBefore(today) || position.getRevokedOn().isBefore(position.getStartOn()))) return "ENDED";
		var member = memberships.findCurrent(position.getClubId(), position.getAccountId());
		if (member.map(person -> person.status()).orElse(null) != MemberStatus.ACTIVE) return "ENDED";
		if (position.getScopeType() == ScopeType.DEPARTMENT) {
			var department = departments.findByClubIdAndIdIn(position.getClubId(), List.of(position.getScopeId())).stream().findFirst()
				.orElseThrow(() -> new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT));
			if (!term.get().id().equals(department.getTermId())) throw new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT);
			if (department.getStatus() != com.clubee.server.modules.org.entity.DepartmentStatus.ACTIVE) return "ENDED";
			if ((position.getRole() == com.clubee.server.modules.org.api.PositionRole.DEPARTMENT_HEAD || position.getRole() == com.clubee.server.modules.org.api.PositionRole.DEPARTMENT_VICE_HEAD)
					&& !position.getScopeId().equals(member.orElseThrow().mainDepartmentId())) return "ENDED";
		}
		if (position.getStartOn().isAfter(today)) return "UPCOMING";
		return StandingPositionPeriod.effective(position, term.get(), today) ? "ACTIVE" : "ENDED";
	}

	boolean canRevoke(PositionAssignment position, UUID actorId) {
		boolean eventCustom = position.getRole() == com.clubee.server.modules.org.api.PositionRole.EVENT_CUSTOM;
		if ((!position.getRole().isStanding() && !eventCustom) || position.getRevokedAt() != null || "ENDED".equals(lifecycleStatus(position))) return false;
		try {
			int level = authority.require(position.getClubId(), actorId, "ORG-12", eventCustom ? position.getScopeType().name() : "CLUB", eventCustom ? position.getScopeId() : position.getClubId());
			var activeRoles = roles.findByClubIdAndArchivedAtIsNull(position.getClubId());
			var effective = holders.find(position.getClubId(), activeRoles).effective();
			int target = activeRoles.stream().filter(role -> effective.getOrDefault(role.getId(), Set.of()).contains(position.getAccountId())).mapToInt(ClubRole::getLevel).min().orElse(Integer.MAX_VALUE);
			if (eventCustom) {
				var ids = positions.findByClubIdAndAccountId(position.getClubId(), position.getAccountId()).stream()
					.filter(held -> "ACTIVE".equals(status(held)))
					.filter(held -> held.getScopeType() == ScopeType.CLUB
						|| held.getScopeType() == ScopeType.EVENT && position.getEventId().equals(held.getScopeId())
						|| held.getScopeType() == ScopeType.SUBCOMMITTEE && position.getScopeType() == ScopeType.SUBCOMMITTEE && position.getScopeId().equals(held.getScopeId()))
					.map(PositionAssignment::getClubRoleId).collect(java.util.stream.Collectors.toSet());
				target = activeRoles.stream().filter(role -> ids.contains(role.getId())).mapToInt(ClubRole::getLevel).min().orElse(Integer.MAX_VALUE);
			}
			var role = activeRoles.stream().filter(item -> item.getId().equals(position.getClubRoleId())).findFirst();
			if (role.isEmpty()) return false;
			return actorId.equals(position.getAccountId()) ? role.get().getLevel() > target : Math.min(role.get().getLevel(), target) > level;
		} catch (BusinessException error) {
			return false;
		}
	}

	void requireMember(UUID clubId, UUID actorId) {
		if (!memberships.findCurrent(clubId, actorId).map(member -> member.canAccessClub()).orElse(false)) throw new BusinessException(ErrorCode.NOT_A_MEMBER);
	}

	static <T> PageResponse<T> page(List<T> rows, int page, int size) {
		int safePage = Math.max(0, page);
		int safeSize = Math.clamp(size, 1, 100);
		int start = (int) Math.min((long) safePage * safeSize, rows.size());
		return new PageResponse<>(rows.subList(start, Math.min(start + safeSize, rows.size())), safePage, safeSize, rows.size(), (rows.size() + safeSize - 1) / safeSize);
	}

	private String normalize(String value) {
		return Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "").replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT);
	}
}
