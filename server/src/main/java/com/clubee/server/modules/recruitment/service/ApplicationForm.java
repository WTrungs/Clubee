package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.exception.FieldErrorDetail;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.recruitment.dto.RecruitmentConfiguration;
import com.clubee.server.modules.recruitment.dto.RecruitmentRequest;
import com.clubee.server.modules.recruitment.dto.SubmitApplicationRequest;
import com.clubee.server.modules.recruitment.entity.SavedAnswer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

record ApplicationForm(List<UUID> choices, List<SavedAnswer> answers, List<FieldErrorDetail> errors) {
    static final int CHOICES_MAX = 3;
    static final int ANSWER_MAX = 2000;

    static ApplicationForm parse(RecruitmentConfiguration configuration, SubmitApplicationRequest request) {
        var errors = new ArrayList<FieldErrorDetail>();
        var choices = choices(configuration, request.choices(), errors);
        var sent = request.answers() == null ? List.<SubmitApplicationRequest.Answer>of()
            : request.answers().stream().filter(Objects::nonNull).toList();
        var answers = new ArrayList<SavedAnswer>();
        for (int index = 0; index < configuration.questions().size(); index++) {
            var question = configuration.questions().get(index);
            var text = textOf(question, sent);
            if (question.required() && text.isEmpty()) errors.add(answerError(index, "Câu này bắt buộc trả lời."));
            else if (TextLength.of(text) > ANSWER_MAX) errors.add(answerError(index, "Tối đa " + ANSWER_MAX + " ký tự."));
            answers.add(new SavedAnswer(question.id(), text));
        }
        return new ApplicationForm(choices, List.copyOf(answers), List.copyOf(errors));
    }

    private static List<UUID> choices(RecruitmentConfiguration configuration, List<String> requested, List<FieldErrorDetail> errors) {
        var sent = requested == null ? List.<String>of() : requested.stream().filter(Objects::nonNull).toList();
        if (sent.isEmpty() || sent.size() > CHOICES_MAX) {
            errors.add(new FieldErrorDetail("choices", "Chọn từ 1 đến " + CHOICES_MAX + " nguyện vọng."));
            return List.of();
        }
        if (new HashSet<>(sent).size() != sent.size()) {
            errors.add(new FieldErrorDetail("choices", "Mỗi ban chỉ chọn một lần."));
            return List.of();
        }
        var allowed = configuration.quotas().stream().map(RecruitmentRequest.Quota::departmentId).collect(Collectors.toSet());
        var parsed = sent.stream().map(QueryParams::uuid).flatMap(Optional::stream).distinct().toList();
        if (parsed.size() != sent.size() || !allowed.containsAll(parsed)) {
            errors.add(new FieldErrorDetail("choices", "Chỉ chọn các ban có chỉ tiêu trong đợt này."));
            return List.of();
        }
        return parsed;
    }

    private static String textOf(RecruitmentRequest.Question question, List<SubmitApplicationRequest.Answer> sent) {
        return sent.stream().filter(answer -> question.id().toString().equals(answer.questionId())).findFirst()
            .map(SubmitApplicationRequest.Answer::text).map(String::strip).orElse("");
    }

    private static FieldErrorDetail answerError(int index, String message) {
        return new FieldErrorDetail("answers[" + index + "].text", message);
    }
}
