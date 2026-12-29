package com.clubee.server.modules.recruitment.service;

import com.clubee.server.modules.account.api.StudentInfo;
import com.clubee.server.modules.club.api.ClubMembershipPolicy;
import com.clubee.server.modules.recruitment.dto.ApplicationAnswer;
import com.clubee.server.modules.recruitment.dto.MyApplication;
import com.clubee.server.modules.recruitment.dto.RecruitmentConfiguration;
import com.clubee.server.modules.recruitment.entity.ApplicationStatus;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.entity.RecruitmentApplication;
import com.clubee.server.modules.recruitment.entity.RecruitmentStatus;
import com.clubee.server.modules.recruitment.entity.SavedAnswer;
import com.clubee.server.modules.recruitment.repository.RecruitmentRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class MyApplicationViews {
    private final RecruitmentRepository recruitments;
    private final RecruitmentConfigurations configurations;
    private final RecruitmentClubs clubs;
    private final RecruitmentPeople people;
    private final InterviewDesk desk;
    private final Clock clock;

    List<MyApplication> of(List<RecruitmentApplication> applications) {
        if (applications.isEmpty()) return List.of();
        var rows = recruitments.findByIdIn(applications.stream().map(RecruitmentApplication::getRecruitmentId).distinct().toList()).stream()
            .collect(Collectors.toMap(Recruitment::getId, Function.identity()));
        var policies = clubs.of(applications.stream().map(RecruitmentApplication::getClubId).toList());
        return applications.stream()
            .map(application -> of(application, rows.get(application.getRecruitmentId()), policies.get(application.getClubId()))).toList();
    }

    MyApplication of(RecruitmentApplication application, Recruitment recruitment, ClubMembershipPolicy club) {
        var now = Instant.now(clock);
        var status = recruitment.statusAt(now);
        var interview = desk.viewOf(application, recruitment, club);
        return new MyApplication(application.getId(),
            new MyApplication.RecruitmentRef(recruitment.getId(), recruitment.getName(), club.clubId(), club.name(), recruitment.getClosesAt(), status),
            application.getStatus(), application.getChoices(), answersOf(application, configurations.of(recruitment)),
            people.studentOf(club, application.getAccountId()).map(StudentInfo::studentId).orElse(null), application.getSubmittedAt(),
            application.getWithdrawnAt(), ApplicationOutcomes.of(application), interview.booking(), actionsOf(application, status, now, interview.canChange()), application.getVersion());
    }

    static boolean withdrawable(RecruitmentApplication application, RecruitmentStatus status) {
        return application.getStatus() == ApplicationStatus.SUBMITTED && status == RecruitmentStatus.OPEN;
    }

    static List<ApplicationAnswer> answersOf(RecruitmentApplication application, RecruitmentConfiguration configuration) {
        var texts = application.getAnswers().stream().collect(Collectors.toMap(SavedAnswer::questionId, SavedAnswer::text));
        return configuration.questions().stream()
            .map(question -> new ApplicationAnswer(question.id(), question.text(), texts.getOrDefault(question.id(), ""))).toList();
    }

    private static List<String> actionsOf(RecruitmentApplication application, RecruitmentStatus status, Instant now, boolean bookable) {
        var actions = new ArrayList<String>();
        if (withdrawable(application, status)) actions.add("WITHDRAW");
        if (application.respondableAt(now)) actions.add("RESPOND");
        if (bookable) actions.add("BOOK_INTERVIEW");
        return List.copyOf(actions);
    }
}
