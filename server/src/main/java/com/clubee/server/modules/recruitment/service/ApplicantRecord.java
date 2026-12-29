package com.clubee.server.modules.recruitment.service;

import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipExit;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.recruitment.dto.ApplicantHistory;
import com.clubee.server.modules.recruitment.dto.ApplicationSummary;
import com.clubee.server.modules.recruitment.entity.ApplicationStatus;
import com.clubee.server.modules.recruitment.entity.RecruitmentApplication;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

record ApplicantRecord(List<RecruitmentApplication> applications, List<MembershipRecord> memberships) {
    static ApplicantRecord of(RecruitmentApplication current, List<RecruitmentApplication> applications, List<MembershipRecord> memberships) {
        return new ApplicantRecord(applications.stream().filter(other -> !other.getId().equals(current.getId())).toList(),
            memberships.stream().filter(membership -> membership.status() == MemberStatus.LEFT && membership.exitKind() != null)
                .sorted(Comparator.comparing(MembershipRecord::leftOn, Comparator.nullsFirst(Comparator.<LocalDate>naturalOrder())).reversed()).toList());
    }

    ApplicationSummary.PriorHistory flags() {
        if (applications.isEmpty() && memberships.isEmpty()) return null;
        boolean failed = applications.stream().map(RecruitmentApplication::getStatus)
            .anyMatch(status -> status == ApplicationStatus.ELIMINATED || status == ApplicationStatus.NOT_ADMITTED);
        boolean removed = memberships.stream().map(MembershipRecord::exitKind)
            .anyMatch(kind -> kind == MembershipExit.REMOVED || kind == MembershipExit.REJECTED);
        return new ApplicationSummary.PriorHistory(applications.size(), failed || removed, memberships.stream().anyMatch(MembershipRecord::hasJoined));
    }

    List<ApplicantHistory.PriorMembership> priorMemberships() {
        return memberships.stream().map(membership -> new ApplicantHistory.PriorMembership(membership.joinedOn(), membership.leftOn(),
            membership.exitKind(), membership.leaveReason())).toList();
    }
}
