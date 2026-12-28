package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.recruitment.entity.RecruitmentApplication;
import com.clubee.server.modules.recruitment.repository.RecruitmentApplicationRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class MyApplicationLock {
    private final RecruitmentApplicationRepository applications;
    private final ClubMutationLock locks;

    RecruitmentApplication acquire(UUID applicationId, UUID accountId) {
        locks.acquire(applications.findClubIdOfMine(applicationId, accountId).orElseThrow(MyApplicationLock::notMine));
        return applications.findByIdAndAccountId(applicationId, accountId).orElseThrow(MyApplicationLock::notMine);
    }

    private static BusinessException notMine() {
        return new BusinessException(ErrorCode.APPLICATION_NOT_FOUND).withDetail("error.application.notMine");
    }
}
