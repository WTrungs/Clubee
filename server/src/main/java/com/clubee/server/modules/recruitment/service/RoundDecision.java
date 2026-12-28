package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.exception.FieldErrorDetail;
import com.clubee.server.modules.recruitment.dto.RoundResultRequest;
import com.clubee.server.modules.recruitment.entity.RoundOutcome;
import java.util.ArrayList;
import java.util.List;

record RoundDecision(RoundOutcome outcome, Integer score, String note, List<FieldErrorDetail> errors) {
    static final int SCORE_MIN = 0;
    static final int SCORE_MAX = 100;
    static final int NOTE_MAX = 1000;
    static final int REASON_MIN = 5;
    static final int REASON_MAX = 500;

    static RoundDecision parse(RoundResultRequest request) {
        var errors = new ArrayList<FieldErrorDetail>();
        var note = request.note() == null ? "" : request.note().strip();
        if ("PASS".equals(request.result())) {
            var score = WholeNumbers.within(request.score(), SCORE_MIN, SCORE_MAX);
            if (score.isEmpty()) errors.add(new FieldErrorDetail("score", "Điểm là số nguyên từ " + SCORE_MIN + " đến " + SCORE_MAX + "."));
            if (TextLength.of(note) > NOTE_MAX) errors.add(new FieldErrorDetail("note", "Nhận xét tối đa " + NOTE_MAX + " ký tự."));
            return new RoundDecision(RoundOutcome.PASS, score.isPresent() ? score.getAsInt() : null, note, List.copyOf(errors));
        }
        if ("FAIL".equals(request.result())) {
            if (!TextLength.within(note, REASON_MIN, REASON_MAX)) {
                errors.add(new FieldErrorDetail("note", "Nhập nhận xét từ " + REASON_MIN + " đến " + REASON_MAX + " ký tự."));
            }
            return new RoundDecision(RoundOutcome.FAIL, null, note, List.copyOf(errors));
        }
        return new RoundDecision(null, null, note, List.of(new FieldErrorDetail("result", "Chọn Đạt hoặc Loại.")));
    }
}
