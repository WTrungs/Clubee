package com.clubee.server.modules.recruitment.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.recruitment.entity.RecruitmentStatus;
import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RecruitmentActionsTest {
    private static final Set<Permission> BOARD = EnumSet.range(Permission.REC_01, Permission.REC_08);

    @Test
    void earlyCloseNeedsAnEmptyRecruitmentThatIsStillOpen() {
        assertThat(RecruitmentActions.of(RecruitmentStatus.UPCOMING, BOARD, false)).contains("EARLY_CLOSE");
        assertThat(RecruitmentActions.of(RecruitmentStatus.OPEN, BOARD, true)).doesNotContain("EARLY_CLOSE");
        assertThat(RecruitmentActions.of(RecruitmentStatus.CLOSED, BOARD, false)).doesNotContain("EARLY_CLOSE");
    }

    @Test
    void closedRecruitmentOnlyKeepsReading() {
        assertThat(RecruitmentActions.of(RecruitmentStatus.CLOSED, BOARD, false)).containsExactly("VIEW_APPLICATIONS");
    }

    @Test
    void eachActionFollowsItsOwnPermission() {
        assertThat(RecruitmentActions.of(RecruitmentStatus.OPEN, Set.of(), false)).isEmpty();
        assertThat(RecruitmentActions.of(RecruitmentStatus.OPEN, Set.of(Permission.REC_01), false)).containsExactly("VIEW_APPLICATIONS");
        assertThat(RecruitmentActions.of(RecruitmentStatus.OPEN, Set.of(Permission.REC_06), false)).containsExactly("ASSIGN_JUDGES");
    }
}
