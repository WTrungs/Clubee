package com.clubee.server.modules.recruitment.service;

import com.clubee.server.modules.recruitment.repository.RecruitmentApplicationRepository;
import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdmissionExpiryScheduler {
    private final RecruitmentApplicationRepository applications;
    private final AdmissionService admissions;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${clubee.recruitment.admission-sweep-ms:60000}")
    public void expireAdmissions() {
        for (var expired : applications.findExpiredAdmissions(Instant.now(clock))) {
            try {
                admissions.expire(expired.clubId(), expired.applicationId());
            } catch (RuntimeException error) {
                log.warn("Admission expiry sweep failed for application {}: {}", expired.applicationId(), error.getClass().getName());
            }
        }
    }
}
