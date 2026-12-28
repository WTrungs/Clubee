package com.clubee.server.modules.recruitment.service;

import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.recruitment.entity.RecruitmentStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class RecruitmentActions {
    private RecruitmentActions() {
    }

    static List<String> of(RecruitmentStatus status, Set<Permission> grants, boolean hasApplications, boolean judge) {
        var actions = new ArrayList<String>();
        boolean closed = status == RecruitmentStatus.CLOSED;
        if (grants.contains(Permission.REC_03) && !status.decided()) actions.add("EDIT");
        if (grants.contains(Permission.REC_06) && !closed) actions.add("ASSIGN_JUDGES");
        if (grants.contains(Permission.REC_03) && !closed && !hasApplications) actions.add("EARLY_CLOSE");
        if (grants.contains(Permission.REC_01)) actions.add("VIEW_APPLICATIONS");
        if (grants.contains(Permission.REC_04) && !status.decided()) actions.add("REVIEW_ROUNDS");
        if (grants.contains(Permission.REC_05) && !status.decided()) actions.add("MANAGE_INTERVIEWS");
        if (judge && !status.decided()) actions.add("JUDGE");
        if (grants.contains(Permission.REC_07) && status == RecruitmentStatus.REVIEWING) actions.add("FINALIZE");
        if (grants.contains(Permission.REC_08) && status == RecruitmentStatus.RESULTS) actions.add("CALL_RESERVE");
        if (grants.contains(Permission.REC_03) && status == RecruitmentStatus.RESULTS) actions.add("CLOSE");
        return List.copyOf(actions);
    }
}
