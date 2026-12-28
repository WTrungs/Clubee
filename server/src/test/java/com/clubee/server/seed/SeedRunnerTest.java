package com.clubee.server.seed;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;

@ExtendWith(MockitoExtension.class)
class SeedRunnerTest {

	@Mock private AccountSeeder accountSeeder;
	@Mock private ClubSeeder clubSeeder;
	@Mock private TermSeeder termSeeder;
	@Mock private DepartmentSeeder departmentSeeder;
	@Mock private MemberSeeder memberSeeder;
	@Mock private OrgSeeder orgSeeder;
	@Mock private RecruitmentSeeder recruitmentSeeder;
	@Mock private RosterSeeder rosterSeeder;
	@Mock private ClubNewsSeeder clubNewsSeeder;
	@Mock private EventSeeder eventSeeder;
	@Mock private AttendanceSeeder attendanceSeeder;
	@Mock private TaskSeeder taskSeeder;
	@Mock private AssetSeeder assetSeeder;
	@Mock private FinanceSeeder financeSeeder;
	@Mock private ContributionSeeder contributionSeeder;
	@Mock private DocumentSeeder documentSeeder;
	@Mock private NotificationSeeder notificationSeeder;
	@Mock private AuditSeeder auditSeeder;

	private SeedRunner runner;

	@BeforeEach
	void setUp() {
		runner = new SeedRunner(accountSeeder, clubSeeder, termSeeder, departmentSeeder, memberSeeder, orgSeeder,
			recruitmentSeeder, rosterSeeder, clubNewsSeeder, eventSeeder, attendanceSeeder, taskSeeder, assetSeeder, financeSeeder,
			contributionSeeder, documentSeeder, notificationSeeder, auditSeeder);
	}

	@Test
	void stopsImmediatelyWhenAccountsAreSkipped() {
		when(accountSeeder.seed(any())).thenReturn(false);

		runner.run(new DefaultApplicationArguments());

		verifyNoInteractions(clubSeeder, termSeeder, departmentSeeder, memberSeeder, orgSeeder, recruitmentSeeder, rosterSeeder, clubNewsSeeder,
			eventSeeder, attendanceSeeder, taskSeeder, assetSeeder, financeSeeder, contributionSeeder,
			documentSeeder, notificationSeeder, auditSeeder);
	}

	@Test
	void runsAllSeedersInDependencyOrder() {
		when(accountSeeder.seed(any())).thenReturn(true);

		runner.run(new DefaultApplicationArguments());

		InOrder order = inOrder(accountSeeder, clubSeeder, termSeeder, departmentSeeder, memberSeeder, orgSeeder, recruitmentSeeder, rosterSeeder,
			clubNewsSeeder, eventSeeder, attendanceSeeder, taskSeeder, assetSeeder, financeSeeder,
			contributionSeeder, documentSeeder, notificationSeeder, auditSeeder);
		order.verify(accountSeeder).seed(any());
		order.verify(clubSeeder).seed(any());
		order.verify(termSeeder).seed(any());
		order.verify(departmentSeeder).seed(any());
		order.verify(memberSeeder).seed(any());
		order.verify(orgSeeder).seed(any());
		order.verify(recruitmentSeeder).seed(any());
		order.verify(rosterSeeder).seed(any());
		order.verify(clubNewsSeeder).seed(any());
		order.verify(eventSeeder).seed(any());
		order.verify(attendanceSeeder).seed(any());
		order.verify(taskSeeder).seed(any());
		order.verify(assetSeeder).seed(any());
		order.verify(financeSeeder).seed(any());
		order.verify(contributionSeeder).seed(any());
		order.verify(documentSeeder).seed(any());
		order.verify(notificationSeeder).seed(any());
		order.verify(auditSeeder).seed(any());
	}

}
