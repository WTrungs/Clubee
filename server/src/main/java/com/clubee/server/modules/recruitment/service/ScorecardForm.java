package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.exception.FieldErrorDetail;
import com.clubee.server.modules.recruitment.dto.ConflictDeclarationRequest;
import com.clubee.server.modules.recruitment.dto.ScoreCriterion;
import com.clubee.server.modules.recruitment.dto.ScorecardRequest;
import com.clubee.server.modules.recruitment.entity.CriterionScore;
import com.clubee.server.modules.recruitment.entity.ScorecardConclusion;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

record ScorecardForm(List<CriterionScore> scores, String comment, ScorecardConclusion conclusion, List<FieldErrorDetail> errors) {
    static final int COMMENT_MAX = 1000;
    static final int RELATION_NOTE_MIN = 5;
    static final int RELATION_NOTE_MAX = 500;

    static ScorecardForm parse(List<ScoreCriterion> criteria, ScorecardRequest request) {
        var errors = new ArrayList<FieldErrorDetail>();
        var sent = request.scores() == null ? List.<ScorecardRequest.Score>of() : request.scores().stream().filter(Objects::nonNull).toList();
        var scores = new ArrayList<CriterionScore>();
        for (int index = 0; index < criteria.size(); index++) {
            var criterion = criteria.get(index);
            var value = sent.stream().filter(score -> criterion.id().equals(score.criterionId())).findFirst().map(ScorecardRequest.Score::score).orElse(null);
            var score = WholeNumbers.within(value, 0, criterion.maxScore());
            if (score.isPresent()) scores.add(new CriterionScore(criterion.id(), criterion.name(), score.getAsInt(), criterion.maxScore()));
            else errors.add(new FieldErrorDetail("scores[" + index + "].score", "Điểm " + criterion.name() + " là số nguyên từ 0 đến " + criterion.maxScore() + "."));
        }
        var comment = strip(request.comment());
        if (TextLength.of(comment) > COMMENT_MAX) errors.add(new FieldErrorDetail("comment", "Nhận xét tối đa " + COMMENT_MAX + " ký tự."));
        var conclusion = Arrays.stream(ScorecardConclusion.values()).filter(value -> value.name().equals(request.conclusion())).findFirst();
        if (conclusion.isEmpty()) errors.add(new FieldErrorDetail("conclusion", "Chọn kết luận."));
        return new ScorecardForm(List.copyOf(scores), comment, conclusion.orElse(null), List.copyOf(errors));
    }

    static Optional<FieldErrorDetail> relationError(ConflictDeclarationRequest request) {
        if (request.related() == null) return Optional.of(new FieldErrorDetail("related", "Chọn có hoặc không có quan hệ với ứng viên."));
        int length = TextLength.of(strip(request.note()));
        if (length > RELATION_NOTE_MAX) return Optional.of(new FieldErrorDetail("note", "Ghi chú tối đa " + RELATION_NOTE_MAX + " ký tự."));
        if (request.related() && length < RELATION_NOTE_MIN) {
            return Optional.of(new FieldErrorDetail("note", "Ghi rõ quan hệ, ít nhất " + RELATION_NOTE_MIN + " ký tự."));
        }
        return Optional.empty();
    }

    static String strip(String text) {
        return text == null ? "" : text.strip();
    }
}
