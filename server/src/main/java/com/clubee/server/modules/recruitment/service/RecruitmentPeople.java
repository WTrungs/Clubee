package com.clubee.server.modules.recruitment.service;

import com.clubee.server.modules.account.api.AccountProfile;
import com.clubee.server.modules.account.api.AccountProfileQuery;
import com.clubee.server.modules.account.api.StudentInfo;
import com.clubee.server.modules.club.api.ClubMembershipPolicy;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class RecruitmentPeople {
    private final AccountProfileQuery profiles;

    Optional<AccountProfile> profileOf(UUID accountId) {
        return Optional.ofNullable(profiles.profilesOf(List.of(accountId)).get(accountId));
    }

    Optional<StudentInfo> studentOf(ClubMembershipPolicy club, UUID accountId) {
        return club.collectsStudentId() ? profileOf(accountId).map(AccountProfile::studentInfo) : Optional.empty();
    }
}
