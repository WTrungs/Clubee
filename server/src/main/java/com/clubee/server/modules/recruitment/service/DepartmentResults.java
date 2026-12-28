package com.clubee.server.modules.recruitment.service;

import com.clubee.server.modules.recruitment.dto.DepartmentResult;
import com.clubee.server.modules.recruitment.dto.RecruitmentDepartment;
import com.clubee.server.modules.recruitment.entity.ApplicationStatus;
import com.clubee.server.modules.recruitment.entity.RecruitmentApplication;
import java.util.List;

final class DepartmentResults {
    private DepartmentResults() {
    }

    static List<DepartmentResult> of(List<RecruitmentDepartment> departments, List<RecruitmentApplication> applications) {
        return departments.stream().map(department -> {
            long pending = count(applications, department, ApplicationStatus.ADMITTED);
            long accepted = count(applications, department, ApplicationStatus.ACCEPTED);
            return new DepartmentResult(department.id(), department.name(), department.quota(), pending, accepted,
                count(applications, department, ApplicationStatus.DECLINED), count(applications, department, ApplicationStatus.RESERVE),
                Math.max(0, department.quota() - pending - accepted));
        }).toList();
    }

    private static long count(List<RecruitmentApplication> applications, RecruitmentDepartment department, ApplicationStatus status) {
        return applications.stream().filter(row -> row.getStatus() == status && department.id().equals(row.getOutcomeDepartmentId())).count();
    }
}
