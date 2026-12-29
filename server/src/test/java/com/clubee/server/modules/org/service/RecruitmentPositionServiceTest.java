package com.clubee.server.modules.org.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.*;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ClubRolePermission;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class RecruitmentPositionServiceTest {
    @Mock OrgMutationAccess access;
    @Mock PermissionAuthority authority;
    @Mock MembershipQuery memberships;
    @Mock ClubRoleRepository roles;
    @Mock ClubRolePermissionRepository permissions;
    @Mock PositionAssignmentRepository positions;
    @Mock RecruitmentRoleSource source;
    @Mock PositionSnapshots snapshots;
    @Mock PositionQueryService queries;
    @Mock PositionJournal journal;
    @Mock RoleHolderService holders;
    @Mock ClubScopeQuery clubs;
    private final UUID club = UUID.randomUUID();
    private final UUID actor = UUID.randomUUID();
    private final UUID person = UUID.randomUUID();
    private final UUID recruitment = UUID.randomUUID();
    private final LocalDate day = LocalDate.of(2026, 12, 29);
    private ClubRole judgeRole;
    private RecruitmentPositionService service;

    @BeforeEach
    void setup() {
        judgeRole = ClubRole.template(club, PositionRole.JUDGE, 5, ScopeType.RECRUITMENT, "violet");
        ReflectionTestUtils.setField(judgeRole, "id", UUID.randomUUID());
        service = new RecruitmentPositionService(access, authority, memberships, roles, permissions, positions,
            source, snapshots, queries, journal, holders, clubs, Clock.fixed(Instant.parse("2026-12-28T17:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh")));
        lenient().when(clubs.nameOf(club)).thenReturn(Optional.of("CLB mẫu"));
    }

    @Test
    void rejectsRemovingHolderWithEqualOrHigherClubAuthority() {
        var judge = judge(person);
        var senior = senior(person, 2);
        when(positions.findByClubIdAndAccountId(club, person)).thenReturn(List.of(judge, senior));
        when(roles.findByClubIdAndArchivedAtIsNull(club)).thenReturn(List.of(judgeRole, roleOf(senior, 2)));
        when(holders.find(eq(club), any())).thenReturn(new RoleHolderService.Holders(Map.of(), Map.of(senior.getClubRoleId(), Set.of(person))));
        when(authority.require(club, actor, "REC-06", "CLUB", club)).thenReturn(2);
        assertThatThrownBy(() -> service.revoke(club, actor, person, recruitment, "Gỡ phân công"))
            .hasMessage("LEVEL_TOO_HIGH");
        verify(positions, never()).saveAndFlush(any());
        verifyNoInteractions(journal);
    }

    @Test
    void cannotRevokeOwnHighestRole() {
        var judge = judge(actor);
        when(positions.findByClubIdAndAccountId(club, actor)).thenReturn(List.of(judge));
        when(roles.findByClubIdAndArchivedAtIsNull(club)).thenReturn(List.of(judgeRole));
        when(holders.find(eq(club), any())).thenReturn(new RoleHolderService.Holders(Map.of(), Map.of(judgeRole.getId(), Set.of(actor))));
        assertThatThrownBy(() -> service.revoke(club, actor, actor, recruitment, "Gỡ phân công"))
            .hasMessage("LEVEL_TOO_HIGH");
        verify(positions, never()).saveAndFlush(any());
    }

    @Test
    void canRevokeOwnLowerRoleWhileKeepingHigherClubRole() {
        var judge = judge(actor);
        var senior = senior(actor, 2);
        when(positions.findByClubIdAndAccountId(club, actor)).thenReturn(List.of(judge, senior));
        when(positions.findByClubId(club)).thenReturn(List.of(judge, senior));
        when(roles.findByClubIdAndArchivedAtIsNull(club)).thenReturn(List.of(judgeRole, roleOf(senior, 2)));
        when(holders.find(eq(club), any())).thenReturn(new RoleHolderService.Holders(Map.of(), Map.of(senior.getClubRoleId(), Set.of(actor))));
        service.revoke(club, actor, actor, recruitment, "Gỡ phân công");
        verify(positions).saveAndFlush(judge);
        verify(journal).notifyChange(eq(judge), eq(actor), eq("REVOKE_ROLE"), eq(day), any());
    }

    @Test
    void lifecycleFinishBypassesHolderLevelAndSelfRevocationGuards() {
        var own = judge(actor);
        var other = judge(person);
        when(positions.findByClubId(club)).thenReturn(List.of(own, other));
        service.finish(club, actor, recruitment, "Đợt tuyển đã đóng");
        verify(access).require(club, actor, "REC-03");
        verifyNoInteractions(authority);
        verify(positions).saveAndFlush(own);
        verify(positions).saveAndFlush(other);
        verify(snapshots, never()).capture(any(), any());
    }

    @Test
    void cannotGrantPermissionsTheActorDoesNotHold() {
        when(access.require(club, actor, "REC-06")).thenReturn(new ClubPermissionResult(ClubPermissionResult.Status.RESOLVED,
            Map.of("REC-06", Set.of(UUID.randomUUID()))));
        when(source.findScope(club, recruitment)).thenReturn(Optional.of(new RecruitmentRoleSource.Scope(recruitment, "Đợt tuyển", true)));
        when(source.assigned(club, recruitment, person)).thenReturn(true);
        when(memberships.findCurrent(club, person)).thenReturn(Optional.of(new MembershipView(UUID.randomUUID(), club, person, MemberStatus.ACTIVE, day)));
        when(roles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(club, PositionRole.JUDGE)).thenReturn(Optional.of(judgeRole));
        when(permissions.findByRoleIdIn(List.of(judgeRole.getId()))).thenReturn(List.of(ClubRolePermission.of(judgeRole.getId(), "REC-01")));
        assertThatThrownBy(() -> service.grant(club, actor, person, recruitment)).hasMessage("FORBIDDEN");
        verify(positions, never()).saveAndFlush(any());
        verifyNoInteractions(journal);
    }

    @Test
    void missingOrDissolvedClubRejectsGrantAndRevokeBeforeWriting() {
        when(clubs.isDissolved(club)).thenReturn(true);
        assertThatThrownBy(() -> service.grant(club, actor, person, recruitment)).hasMessage("CLUB_DISSOLVED");
        assertThatThrownBy(() -> service.revoke(club, actor, person, recruitment, "Gỡ phân công")).hasMessage("CLUB_DISSOLVED");
        when(clubs.nameOf(club)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.grant(club, actor, person, recruitment)).hasMessage("CLUB_NOT_FOUND");
        verifyNoInteractions(positions, snapshots, journal);
    }

    @Test
    void closedSourceRejectsGrantBeforeWriting() {
        when(source.findScope(club, recruitment)).thenReturn(Optional.of(new RecruitmentRoleSource.Scope(recruitment, "Đợt tuyển", false)));
        assertThatThrownBy(() -> service.grant(club, actor, person, recruitment)).hasMessage("INVALID_TRANSITION");
        verifyNoInteractions(positions, snapshots, journal);
    }

    @Test
    void futureOrExpiredHigherRoleDoesNotPermitSelfRevocation() {
        var judge = judge(actor);
        var senior = senior(actor, 2);
        when(positions.findByClubIdAndAccountId(club, actor)).thenReturn(List.of(judge, senior));
        when(roles.findByClubIdAndArchivedAtIsNull(club)).thenReturn(List.of(judgeRole, roleOf(senior, 2)));
        when(holders.find(eq(club), any())).thenReturn(new RoleHolderService.Holders(Map.of(), Map.of(judgeRole.getId(), Set.of(actor))));
        assertThatThrownBy(() -> service.revoke(club, actor, actor, recruitment, "Gỡ phân công"))
            .hasMessage("LEVEL_TOO_HIGH");
        verify(positions, never()).saveAndFlush(any());
    }

    private PositionAssignment judge(UUID account) {
        return PositionAssignment.judge(club, account, judgeRole, recruitment, day, actor);
    }

    private PositionAssignment senior(UUID account, int level) {
        var role = ClubRole.custom(club, "Quản trị", level, ScopeType.CLUB, "blue", actor);
        ReflectionTestUtils.setField(role, "id", UUID.randomUUID());
        return PositionAssignment.customStanding(club, account, role, ScopeType.CLUB, club, day, day.plusMonths(1), actor);
    }

    private ClubRole roleOf(PositionAssignment position, int level) {
        var role = ClubRole.custom(club, "Quản trị", level, ScopeType.CLUB, "blue", actor);
        ReflectionTestUtils.setField(role, "id", position.getClubRoleId());
        return role;
    }
}
