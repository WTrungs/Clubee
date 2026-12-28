package com.clubee.server.modules.recruitment.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.common.exception.FieldErrorDetail;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.recruitment.dto.ConflictDeclarationRequest;
import com.clubee.server.modules.recruitment.dto.RecruitmentConfiguration;
import com.clubee.server.modules.recruitment.dto.RecruitmentRequest;
import com.clubee.server.modules.recruitment.dto.ScoreCriterion;
import com.clubee.server.modules.recruitment.dto.ScorecardRequest;
import com.clubee.server.modules.recruitment.entity.CriterionScore;
import com.clubee.server.modules.recruitment.entity.Scorecard;
import com.clubee.server.modules.recruitment.entity.ScorecardConclusion;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ScoreRulesTest {
    private static final List<ScoreCriterion> CRITERIA = List.of(new ScoreCriterion("a", "Âm nhạc", 40), new ScoreCriterion("b", "Thái độ", 30),
        new ScoreCriterion("c", "Đồng đội", 30));

    @Test
    void recruitmentWithoutCriteriaUsesOneGeneralCriterion() {
        assertThat(ScoreRules.criteriaOf(configuration(List.of()))).containsExactly(new ScoreCriterion("general", "Đánh giá chung", 100));
        var id = UUID.randomUUID();
        assertThat(ScoreRules.criteriaOf(configuration(List.of(new RecruitmentRequest.Criterion(id, "Âm nhạc", 40)))))
            .containsExactly(new ScoreCriterion(id.toString(), "Âm nhạc", 40));
    }

    @Test
    void percentIsRoundedShareOfTheMaximum() {
        assertThat(ScoreRules.percentOf(card(false))).isNull();
        assertThat(ScoreRules.percentOf(scored(36, 40, 27, 30, 27, 30))).isEqualTo(90);
        assertThat(ScoreRules.percentOf(scored(1, 8))).isEqualTo(13);
        assertThat(ScoreRules.percentOf(scored(0, 40))).isZero();
        assertThat(ScoreRules.percentOf(scored(40, 40))).isEqualTo(100);
    }

    @Test
    void averageSkipsRelatedJudgesAndUnscoredCards() {
        assertThat(ScoreRules.averageOf(List.of())).isNull();
        assertThat(ScoreRules.averageOf(List.of(card(true), card(false)))).isNull();
        assertThat(ScoreRules.averageOf(List.of(scored(76, 100), scored(81, 100), card(true), card(false)))).isEqualTo(79);
    }

    @Test
    void cardNeedsEveryCriterionWithinItsOwnMaximum() {
        var form = ScorecardForm.parse(CRITERIA, new ScorecardRequest(List.of(score("a", "41"), score("b", "7.5")), "c".repeat(1001), null, null));
        assertThat(form.errors()).extracting(FieldErrorDetail::field)
            .containsExactly("scores[0].score", "scores[1].score", "scores[2].score", "comment", "conclusion");
        assertThat(form.errors().getFirst().message()).isEqualTo("Điểm Âm nhạc là số nguyên từ 0 đến 40.");
        var valid = ScorecardForm.parse(CRITERIA, new ScorecardRequest(List.of(score("c", "0"), score("a", "40"), score("b", "30"), score("x", "9")),
            " Tốt. ", "CONSIDER", null));
        assertThat(valid.errors()).isEmpty();
        assertThat(valid.scores()).extracting(CriterionScore::criterionId).containsExactly("a", "b", "c");
        assertThat(valid.comment()).isEqualTo("Tốt.");
        assertThat(valid.conclusion()).isEqualTo(ScorecardConclusion.CONSIDER);
    }

    @Test
    void relationNeedsAnAnswerAndANoteWhenRelated() {
        assertThat(relationField(null, "")).isEqualTo("related");
        assertThat(relationField(true, "")).isEqualTo("note");
        assertThat(relationField(true, "Bạn 👎")).isNull();
        assertThat(relationField(true, "Em 👎")).isEqualTo("note");
        assertThat(relationField(true, "Anh em họ.")).isNull();
        assertThat(relationField(false, "")).isNull();
        assertThat(relationField(false, "n".repeat(501))).isEqualTo("note");
    }

    private static String relationField(Boolean related, String note) {
        return ScorecardForm.relationError(new ConflictDeclarationRequest(related, note)).map(FieldErrorDetail::field).orElse(null);
    }

    private static ScorecardRequest.Score score(String criterion, String value) {
        return new ScorecardRequest.Score(criterion, new BigDecimal(value));
    }

    private static Scorecard scored(int... scoreAndMax) {
        var card = card(false);
        var scores = new java.util.ArrayList<CriterionScore>();
        for (int index = 0; index < scoreAndMax.length; index += 2) scores.add(new CriterionScore("c" + index, "Tiêu chí", scoreAndMax[index], scoreAndMax[index + 1]));
        card.submit(scores, "", ScorecardConclusion.PASS, RecruitmentSamples.START);
        return card;
    }

    private static Scorecard card(boolean related) {
        return Scorecard.declare(RecruitmentSamples.application(1), RecruitmentSamples.SCREEN, "Lọc đơn", new PersonName(UUID.randomUUID(), "Giám khảo"),
            related, related ? "Anh em họ." : "", RecruitmentSamples.START);
    }

    private static RecruitmentConfiguration configuration(List<RecruitmentRequest.Criterion> criteria) {
        return new RecruitmentConfiguration(List.of(), RecruitmentSamples.ROUNDS, List.of(), criteria);
    }
}
