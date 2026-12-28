package com.clubee.server.modules.recruitment.service;

import static com.clubee.server.modules.recruitment.service.RecruitmentSamples.INTERVIEW;
import static com.clubee.server.modules.recruitment.service.RecruitmentSamples.ROUNDS;
import static com.clubee.server.modules.recruitment.service.RecruitmentSamples.SCREEN;
import static com.clubee.server.modules.recruitment.service.RecruitmentSamples.application;
import static com.clubee.server.modules.recruitment.service.RecruitmentSamples.failed;
import static com.clubee.server.modules.recruitment.service.RecruitmentSamples.passed;
import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.modules.recruitment.dto.RoundStat;
import com.clubee.server.modules.recruitment.entity.RecruitmentStatus;
import com.clubee.server.modules.recruitment.entity.RoundState;
import java.util.List;
import org.junit.jupiter.api.Test;

class ApplicationProgressTest {
    @Test
    void movesThroughRoundsAndAddsUpPassedScores() {
        assertThat(passed(application(1)).currentRoundId()).isEqualTo(SCREEN);
        var screened = passed(application(2), 70);
        assertThat(screened.currentRoundId()).isEqualTo(INTERVIEW);
        assertThat(screened.passedAll()).isFalse();
        var done = passed(application(3), 70, 85);
        assertThat(done.currentRoundId()).isNull();
        assertThat(done.passedAll()).isTrue();
        assertThat(done.totalScore()).isEqualTo(155);
    }

    @Test
    void eliminatedAndWithdrawnApplicationsHaveNoCurrentRound() {
        var eliminated = failed(application(1));
        assertThat(eliminated.currentRoundId()).isNull();
        assertThat(eliminated.totalScore()).isZero();
        var withdrawn = application(2);
        withdrawn.withdraw(RecruitmentSamples.START);
        assertThat(passed(withdrawn, 70).currentRoundId()).isNull();
        assertThat(passed(withdrawn, 70).editable(SCREEN, RecruitmentStatus.OPEN)).isFalse();
    }

    @Test
    void resultLocksOnceTheNextRoundIsDecidedOrTheRecruitmentIs() {
        var screened = passed(application(1), 70);
        assertThat(screened.editable(SCREEN, RecruitmentStatus.REVIEWING)).isTrue();
        assertThat(screened.editable(SCREEN, RecruitmentStatus.RESULTS)).isFalse();
        assertThat(screened.editable(SCREEN, RecruitmentStatus.CLOSED)).isFalse();
        var done = passed(application(2), 70, 85);
        assertThat(done.editable(SCREEN, RecruitmentStatus.OPEN)).isFalse();
        assertThat(done.editable(INTERVIEW, RecruitmentStatus.OPEN)).isTrue();
    }

    @Test
    void filtersAndCountsByRoundState() {
        var waiting = passed(application(1));
        var screened = passed(application(2), 70);
        var eliminated = failed(application(3));
        assertThat(waiting.matches(SCREEN, RoundState.PENDING)).isTrue();
        assertThat(waiting.matches(INTERVIEW, null)).isFalse();
        assertThat(screened.matches(SCREEN, null)).isTrue();
        assertThat(screened.matches(SCREEN, RoundState.PENDING)).isFalse();
        assertThat(eliminated.matches(SCREEN, RoundState.FAILED)).isTrue();
        assertThat(ApplicationProgress.statsOf(ROUNDS, List.of(waiting, screened, eliminated)))
            .containsExactly(new RoundStat(SCREEN, 1, 1, 1), new RoundStat(INTERVIEW, 1, 0, 0));
    }
}
