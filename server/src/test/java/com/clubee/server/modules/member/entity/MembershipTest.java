package com.clubee.server.modules.member.entity;

import static org.assertj.core.api.Assertions.*;
import com.clubee.server.modules.member.api.MemberStatus;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MembershipTest {
    @Test
    void leaveAndReturnKeepTheSameMembershipAndJoiningDate() {
        var joined = LocalDate.of(2026, 1, 1);
        var membership = Membership.of(UUID.randomUUID(), UUID.randomUUID(), MemberStatus.ACTIVE, joined, null, UUID.randomUUID());
        var department = membership.getMainDepartmentId();
        membership.putOnLeave();
        assertThat(membership.getStatus()).isEqualTo(MemberStatus.ON_LEAVE);
        assertThatThrownBy(membership::putOnLeave).isInstanceOf(IllegalStateException.class);
        membership.returnToActive();
        assertThat(membership.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(membership.getJoinedOn()).isEqualTo(joined);
        assertThat(membership.getMainDepartmentId()).isEqualTo(department);
        assertThatThrownBy(membership::returnToActive).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void probationAndLeftMembershipsCannotEnterLeave() {
        for (var status : new MemberStatus[]{MemberStatus.PROBATION, MemberStatus.PENDING, MemberStatus.LEFT}) {
            var membership = Membership.of(UUID.randomUUID(), UUID.randomUUID(), status, null, null, null);
            assertThatThrownBy(membership::putOnLeave).isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(membership::returnToActive).isInstanceOf(IllegalStateException.class);
        }
    }
}
