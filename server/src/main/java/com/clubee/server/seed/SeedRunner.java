package com.clubee.server.seed;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
@Order(0)
public class SeedRunner implements ApplicationRunner {

	private final AccountSeeder accountSeeder;

	private final ClubSeeder clubSeeder;

	private final TermSeeder termSeeder;

	private final DepartmentSeeder departmentSeeder;

	private final MemberSeeder memberSeeder;

	private final OrgSeeder orgSeeder;

	private final RosterSeeder rosterSeeder;

	private final ClubNewsSeeder clubNewsSeeder;

	private final EventSeeder eventSeeder;

	private final AttendanceSeeder attendanceSeeder;

	private final TaskSeeder taskSeeder;

	private final AssetSeeder assetSeeder;

	private final FinanceSeeder financeSeeder;

	private final ContributionSeeder contributionSeeder;

	private final DocumentSeeder documentSeeder;

	private final RecruitmentSeeder recruitmentSeeder;

	private final NotificationSeeder notificationSeeder;

	private final AuditSeeder auditSeeder;

	public SeedRunner(
		AccountSeeder accountSeeder,
		ClubSeeder clubSeeder,
		TermSeeder termSeeder,
		DepartmentSeeder departmentSeeder,
		MemberSeeder memberSeeder,
		OrgSeeder orgSeeder,
		RosterSeeder rosterSeeder,
		ClubNewsSeeder clubNewsSeeder,
		EventSeeder eventSeeder,
		AttendanceSeeder attendanceSeeder,
		TaskSeeder taskSeeder,
		AssetSeeder assetSeeder,
		FinanceSeeder financeSeeder,
		ContributionSeeder contributionSeeder,
		DocumentSeeder documentSeeder,
		RecruitmentSeeder recruitmentSeeder,
		NotificationSeeder notificationSeeder,
		AuditSeeder auditSeeder) {
		this.accountSeeder = accountSeeder;
		this.clubSeeder = clubSeeder;
		this.termSeeder = termSeeder;
		this.departmentSeeder = departmentSeeder;
		this.memberSeeder = memberSeeder;
		this.orgSeeder = orgSeeder;
		this.rosterSeeder = rosterSeeder;
		this.clubNewsSeeder = clubNewsSeeder;
		this.eventSeeder = eventSeeder;
		this.attendanceSeeder = attendanceSeeder;
		this.taskSeeder = taskSeeder;
		this.assetSeeder = assetSeeder;
		this.financeSeeder = financeSeeder;
		this.contributionSeeder = contributionSeeder;
		this.documentSeeder = documentSeeder;
		this.recruitmentSeeder = recruitmentSeeder;
		this.notificationSeeder = notificationSeeder;
		this.auditSeeder = auditSeeder;
	}

	@Override
	public void run(ApplicationArguments args) {
		SeedContext context = new SeedContext();
		if (!accountSeeder.seed(context)) {
			return;
		}
		clubSeeder.seed(context);
		termSeeder.seed(context);
		departmentSeeder.seed(context);
		memberSeeder.seed(context);
		orgSeeder.seed(context);
		rosterSeeder.seed(context);
		clubNewsSeeder.seed(context);
		eventSeeder.seed(context);
		attendanceSeeder.seed(context);
		taskSeeder.seed(context);
		assetSeeder.seed(context);
		financeSeeder.seed(context);
		termSeeder.captureHistory(context);
		contributionSeeder.seed(context);
		documentSeeder.seed(context);
		recruitmentSeeder.seed(context);
		notificationSeeder.seed(context);
		auditSeeder.seed(context);
	}

}
