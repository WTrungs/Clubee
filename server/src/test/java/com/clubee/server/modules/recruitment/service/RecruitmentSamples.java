package com.clubee.server.modules.recruitment.service;

import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.recruitment.dto.RecruitmentConfiguration;
import com.clubee.server.modules.recruitment.dto.RecruitmentRequest;
import com.clubee.server.modules.recruitment.entity.DepartmentChoice;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.entity.RecruitmentApplication;
import com.clubee.server.modules.recruitment.entity.RoundOutcome;
import com.clubee.server.modules.recruitment.entity.RoundResult;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.test.util.ReflectionTestUtils;

final class RecruitmentSamples {
    static final Instant START = Instant.parse("2026-12-01T01:00:00Z");
    static final UUID SCREEN = UUID.randomUUID();
    static final UUID INTERVIEW = UUID.randomUUID();
    static final List<RecruitmentRequest.Round> ROUNDS = List.of(new RecruitmentRequest.Round(SCREEN, "Lọc đơn"),
        new RecruitmentRequest.Round(INTERVIEW, "Phỏng vấn"));
    private static final PersonName REVIEWER = new PersonName(UUID.randomUUID(), "Người Xét Đơn");

    private RecruitmentSamples() {
    }

    static Recruitment recruitment() {
        var row = Recruitment.create(UUID.randomUUID(), UUID.randomUUID(), "Đợt tuyển mẫu", "", START, START.plusSeconds(86400), "{}");
        ReflectionTestUtils.setField(row, "id", UUID.randomUUID());
        return row;
    }

    static RecruitmentConfiguration configuration(List<RecruitmentRequest.Quota> quotas) {
        return new RecruitmentConfiguration(quotas, ROUNDS, List.of(), List.of());
    }

    static RecruitmentApplication application(int minutesAfterOpening, UUID... choices) {
        var picked = choices.length == 0 ? new UUID[] {UUID.randomUUID()} : choices;
        var row = RecruitmentApplication.submit(recruitment(), UUID.randomUUID(), "Ứng viên mẫu",
            Arrays.stream(picked).map(id -> new DepartmentChoice(id, "Ban mẫu")).toList(), List.of(), START.plusSeconds(60L * minutesAfterOpening));
        ReflectionTestUtils.setField(row, "id", UUID.randomUUID());
        return row;
    }

    static RoundResult pass(RecruitmentApplication application, UUID roundId, int score) {
        return RoundResult.of(application, roundId, "Vòng").decide(RoundOutcome.PASS, score, "", REVIEWER, START);
    }

    static RoundResult fail(RecruitmentApplication application, UUID roundId) {
        return RoundResult.of(application, roundId, "Vòng").decide(RoundOutcome.FAIL, null, "Chưa phù hợp.", REVIEWER, START);
    }

    static ApplicationProgress passed(RecruitmentApplication application, int... scores) {
        var results = new ArrayList<RoundResult>();
        IntStream.range(0, scores.length).forEach(index -> results.add(pass(application, ROUNDS.get(index).id(), scores[index])));
        return ApplicationProgress.of(application, ROUNDS, results);
    }

    static ApplicationProgress failed(RecruitmentApplication application) {
        application.reviewed(RoundOutcome.FAIL);
        return ApplicationProgress.of(application, ROUNDS, List.of(fail(application, SCREEN)));
    }
}
