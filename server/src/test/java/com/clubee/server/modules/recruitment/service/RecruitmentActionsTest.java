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
        assertThat(RecruitmentActions.of(RecruitmentStatus.UPCOMING, BOARD, false, false)).contains("EARLY_CLOSE");
        assertThat(RecruitmentActions.of(RecruitmentStatus.OPEN, BOARD, true, false)).doesNotContain("EARLY_CLOSE");
        assertThat(RecruitmentActions.of(RecruitmentStatus.CLOSED, BOARD, false, false)).doesNotContain("EARLY_CLOSE");
    }

    @Test
    void closedRecruitmentOnlyKeepsReading() {
        assertThat(RecruitmentActions.of(RecruitmentStatus.CLOSED, BOARD, false, false)).containsExactly("VIEW_APPLICATIONS");
    }

    @Test
    void judgesScoreUntilResultsAreDecided() {
        assertThat(RecruitmentActions.of(RecruitmentStatus.OPEN, Set.of(), true, true)).containsExactly("JUDGE");
        assertThat(RecruitmentActions.of(RecruitmentStatus.RESULTS, Set.of(), true, true)).isEmpty();
    }

    @Test
    void resultsOpenReserveCallsAndClosing() {
        assertThat(RecruitmentActions.of(RecruitmentStatus.OPEN, BOARD, true, false)).doesNotContain("FINALIZE", "CALL_RESERVE", "CLOSE");
        assertThat(RecruitmentActions.of(RecruitmentStatus.REVIEWING, BOARD, true, false)).contains("FINALIZE").doesNotContain("CALL_RESERVE", "CLOSE");
        assertThat(RecruitmentActions.of(RecruitmentStatus.RESULTS, BOARD, true, false))
            .containsExactly("ASSIGN_JUDGES", "VIEW_APPLICATIONS", "CALL_RESERVE", "CLOSE");
    }

    @Test
    void eachActionFollowsItsOwnPermission() {
        assertThat(RecruitmentActions.of(RecruitmentStatus.OPEN, Set.of(), false, false)).isEmpty();
        assertThat(RecruitmentActions.of(RecruitmentStatus.OPEN, Set.of(Permission.REC_01), false, false)).containsExactly("VIEW_APPLICATIONS");
        assertThat(RecruitmentActions.of(RecruitmentStatus.OPEN, Set.of(Permission.REC_06), false, false)).containsExactly("ASSIGN_JUDGES");
    }
}
