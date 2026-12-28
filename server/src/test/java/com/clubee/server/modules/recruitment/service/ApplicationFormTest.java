package com.clubee.server.modules.recruitment.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.common.exception.FieldErrorDetail;
import com.clubee.server.modules.recruitment.dto.RecruitmentConfiguration;
import com.clubee.server.modules.recruitment.dto.RecruitmentRequest;
import com.clubee.server.modules.recruitment.dto.SubmitApplicationRequest;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ApplicationFormTest {
    private final UUID music = UUID.randomUUID();
    private final UUID media = UUID.randomUUID();
    private final UUID logistics = UUID.randomUUID();
    private final UUID required = UUID.randomUUID();
    private final UUID optional = UUID.randomUUID();
    private final RecruitmentConfiguration configuration = new RecruitmentConfiguration(
        List.of(new RecruitmentRequest.Quota(music, 5), new RecruitmentRequest.Quota(media, 3), new RecruitmentRequest.Quota(logistics, 1)),
        List.of(new RecruitmentRequest.Round(UUID.randomUUID(), "Lọc đơn")),
        List.of(new RecruitmentRequest.Question(required, "Vì sao bạn muốn tham gia?", true),
            new RecruitmentRequest.Question(optional, "Bạn rảnh khi nào?", false)), List.of());

    @Test
    void keepsChoiceOrderAndFillsEveryQuestion() {
        var form = parse(List.of(media.toString(), music.toString()), answer(required, "  Muốn học đàn.  "));
        assertThat(form.errors()).isEmpty();
        assertThat(form.choices()).containsExactly(media, music);
        assertThat(form.answers()).extracting("questionId", "text")
            .containsExactly(org.assertj.core.groups.Tuple.tuple(required, "Muốn học đàn."), org.assertj.core.groups.Tuple.tuple(optional, ""));
    }

    @Test
    void reportsDuplicateChoicesAndBlankRequiredAnswersTogether() {
        var form = parse(List.of(music.toString(), music.toString()), answer(required, " "));
        assertThat(form.errors()).containsExactly(new FieldErrorDetail("choices", "Mỗi ban chỉ chọn một lần."),
            new FieldErrorDetail("answers[0].text", "Câu này bắt buộc trả lời."));
    }

    @Test
    void limitsNumberOfChoices() {
        assertThat(choiceErrors(List.of())).containsExactly("Chọn từ 1 đến 3 nguyện vọng.");
        assertThat(choiceErrors(null)).containsExactly("Chọn từ 1 đến 3 nguyện vọng.");
        assertThat(choiceErrors(Arrays.asList(music.toString(), media.toString(), logistics.toString(), UUID.randomUUID().toString())))
            .containsExactly("Chọn từ 1 đến 3 nguyện vọng.");
        assertThat(choiceErrors(List.of(music.toString(), media.toString(), logistics.toString()))).isEmpty();
    }

    @Test
    void rejectsDepartmentsWithoutQuotaAndMalformedIds() {
        assertThat(choiceErrors(List.of(UUID.randomUUID().toString()))).containsExactly("Chỉ chọn các ban có chỉ tiêu trong đợt này.");
        assertThat(choiceErrors(List.of(music.toString(), "d-design"))).containsExactly("Chỉ chọn các ban có chỉ tiêu trong đợt này.");
        assertThat(choiceErrors(List.of(music.toString(), music.toString().toUpperCase(java.util.Locale.ROOT))))
            .containsExactly("Chỉ chọn các ban có chỉ tiêu trong đợt này.");
    }

    @Test
    void limitsAnswerLengthEvenForOptionalQuestions() {
        var form = parse(List.of(music.toString()), answer(required, "a".repeat(2000)), answer(optional, "b".repeat(2001)));
        assertThat(form.errors()).containsExactly(new FieldErrorDetail("answers[1].text", "Tối đa 2000 ký tự."));
    }

    private List<String> choiceErrors(List<String> choices) {
        return ApplicationForm.parse(configuration, new SubmitApplicationRequest(choices, List.of(answer(required, "Có lý do.")))).errors().stream()
            .map(FieldErrorDetail::message).toList();
    }

    private ApplicationForm parse(List<String> choices, SubmitApplicationRequest.Answer... answers) {
        return ApplicationForm.parse(configuration, new SubmitApplicationRequest(choices, List.of(answers)));
    }

    private static SubmitApplicationRequest.Answer answer(UUID question, String text) {
        return new SubmitApplicationRequest.Answer(question.toString(), text);
    }
}
