package com.clubee.server.modules.statistics.controller;

import static org.hamcrest.Matchers.hasKey;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.clubee.server.common.config.SecurityConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.ProblemFactory;
import com.clubee.server.common.export.ExportedFile;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.common.security.ProblemAccessDeniedHandler;
import com.clubee.server.common.security.ProblemAuthenticationEntryPoint;
import com.clubee.server.common.security.ProblemResponseWriter;
import com.clubee.server.common.security.SessionAuthenticator;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.attendance.api.AttendanceTally;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.report.api.ReportPeriodQuery;
import com.clubee.server.modules.report.api.ReportRange;
import com.clubee.server.modules.statistics.dto.DepartmentReportResponse;
import com.clubee.server.modules.statistics.dto.ReportDepartmentResponse;
import com.clubee.server.modules.statistics.service.DepartmentReportService;
import com.clubee.server.modules.task.api.TaskTally;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(controllers = DepartmentReportController.class)
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class,
	SessionAuthenticator.class})
class DepartmentReportControllerTest {

	private static final String OPTIONS = "/api/v1/clubs/{clubId}/report-departments";

	private static final String REPORT = "/api/v1/clubs/{clubId}/departments/{departmentId}/report";

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID DEPARTMENT_ID = UUID.randomUUID();

	private static final CurrentUser USER = new CurrentUser(UUID.randomUUID(), "USER");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private DepartmentReportService reportService;

	@Test
	void everyOperationNeedsSession() throws Exception {
		mockMvc.perform(get(OPTIONS, CLUB_ID)).andExpect(status().isUnauthorized());
		mockMvc.perform(get(REPORT, CLUB_ID, DEPARTMENT_ID)).andExpect(status().isUnauthorized());
		mockMvc.perform(get(REPORT + "/export", CLUB_ID, DEPARTMENT_ID)).andExpect(status().isUnauthorized());
		verifyNoInteractions(reportService);
	}

	@Test
	void optionsAreAPlainArray() throws Exception {
		when(reportService.departments(CLUB_ID, USER.id())).thenReturn(List.of())
			.thenReturn(List.of(new ReportDepartmentResponse(DEPARTMENT_ID, "Nội dung")));
		mockMvc.perform(get(OPTIONS, CLUB_ID).with(user())).andExpect(status().isOk()).andExpect(content().json("[]"));
		mockMvc.perform(get(OPTIONS, CLUB_ID).with(user())).andExpect(status().isOk())
			.andExpect(jsonPath("$[0].id").value(DEPARTMENT_ID.toString()))
			.andExpect(jsonPath("$[0].name").value("Nội dung"));
	}

	@Test
	void reportPassesPeriodAndKeepsNullTitle() throws Exception {
		UUID personId = UUID.randomUUID();
		when(reportService.report(CLUB_ID, DEPARTMENT_ID, USER.id(),
			new ReportPeriodQuery("CUSTOM", null, "2026-12-01", "2026-12-31"))).thenReturn(new DepartmentReportResponse(
				new ReportDepartmentResponse(DEPARTMENT_ID, "Nội dung"),
				new ReportRange("Tùy chọn", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)),
				List.of(new DepartmentReportResponse.Row(new PersonName(personId, "Nguyễn Văn An"),
					MemberStatus.ON_LEAVE, null, new TaskTally(1, 2, 3, 4), AttendanceTally.of(1, 0, 0, 1)))));

		mockMvc.perform(get(REPORT, CLUB_ID, DEPARTMENT_ID).with(user()).param("period", "CUSTOM")
			.param("from", "2026-12-01").param("to", "2026-12-31"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.department.name").value("Nội dung"))
			.andExpect(jsonPath("$.range.from").value("2026-12-01"))
			.andExpect(jsonPath("$.rows[0].person.id").value(personId.toString()))
			.andExpect(jsonPath("$.rows[0].status").value("ON_LEAVE"))
			.andExpect(jsonPath("$.rows[0]", hasKey("positionTitle")))
			.andExpect(jsonPath("$.rows[0].positionTitle").isEmpty())
			.andExpect(jsonPath("$.rows[0].tasks.doneLate").value(2))
			.andExpect(jsonPath("$.rows[0].attendance.rate").value(0.5));
	}

	@Test
	void refusalNamesWhoMayRead() throws Exception {
		when(reportService.report(CLUB_ID, DEPARTMENT_ID, USER.id(), new ReportPeriodQuery(null, null, null, null)))
			.thenThrow(new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.report.forbidden.department"));

		mockMvc.perform(get(REPORT, CLUB_ID, DEPARTMENT_ID).with(user())).andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"))
			.andExpect(jsonPath("$.detail")
				.value("Báo cáo ban chỉ ban chủ nhiệm, trưởng và phó của ban đó xem được."));
	}

	@Test
	void exportPassesFormatAndPeriod() throws Exception {
		byte[] bytes = { 7, 8 };
		when(reportService.export(CLUB_ID, DEPARTMENT_ID, USER.id(), "pdf",
			new ReportPeriodQuery("MONTH", "2026-12", null, null)))
			.thenReturn(new ExportedFile(bytes, "bao-cao-ban-noi-dung-2026-12-23.pdf", "application/pdf"));

		mockMvc.perform(get(REPORT + "/export", CLUB_ID, DEPARTMENT_ID).with(user()).param("format", "pdf")
			.param("period", "MONTH").param("key", "2026-12"))
			.andExpect(status().isOk())
			.andExpect(header().string("Cache-Control", "no-store"))
			.andExpect(header().string("Content-Type", "application/pdf"))
			.andExpect(header().string("Content-Disposition",
				"attachment; filename=\"bao-cao-ban-noi-dung-2026-12-23.pdf\"; "
				+ "filename*=UTF-8''bao-cao-ban-noi-dung-2026-12-23.pdf"))
			.andExpect(content().bytes(bytes));
	}

	private static RequestPostProcessor user() {
		return authentication(new UsernamePasswordAuthenticationToken(USER, null, USER.authorities()));
	}

}
