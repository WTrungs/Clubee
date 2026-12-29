package com.clubee.server.modules.recruitment.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.common.exception.FieldErrorDetail;
import com.clubee.server.modules.recruitment.dto.RoundResultRequest;
import com.clubee.server.modules.recruitment.entity.RoundOutcome;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class RoundDecisionTest {
    @Test
    void passNeedsAWholeScoreWithinRange() {
        for (var score : List.of("0", "100", "70", "70.0", "1E+2")) {
            assertThat(fields("PASS", score, "")).as(score).isEmpty();
        }
        for (var score : List.of("-1", "101", "7.5", "1E+999999")) {
            assertThat(fields("PASS", score, "")).as(score).containsExactly("score");
        }
        assertThat(fields("PASS", null, "")).containsExactly("score");
        assertThat(fields("PASS", "70", "n".repeat(1001))).containsExactly("note");
    }

    @Test
    void failNeedsAReasonAndDropsTheScore() {
        assertThat(fields("FAIL", null, "ngắn")).containsExactly("note");
        assertThat(fields("FAIL", null, "Tệ 👎")).containsExactly("note");
        assertThat(fields("FAIL", null, "Tệ quá 👎")).isEmpty();
        assertThat(fields("FAIL", null, "n".repeat(501))).containsExactly("note");
        var decision = RoundDecision.parse(new RoundResultRequest("FAIL", BigDecimal.TEN, "  Chưa phù hợp.  ", 0L));
        assertThat(decision.errors()).isEmpty();
        assertThat(decision.outcome()).isEqualTo(RoundOutcome.FAIL);
        assertThat(decision.score()).isNull();
        assertThat(decision.note()).isEqualTo("Chưa phù hợp.");
    }

    @Test
    void unknownResultIsTheOnlyErrorReported() {
        assertThat(fields("MAYBE", "500", "")).containsExactly("result");
        assertThat(fields(null, null, null)).containsExactly("result");
    }

    private static List<String> fields(String result, String score, String note) {
        return RoundDecision.parse(new RoundResultRequest(result, score == null ? null : new BigDecimal(score), note, 0L)).errors().stream()
            .map(FieldErrorDetail::field).toList();
    }
}
