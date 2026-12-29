package com.clubee.server.modules.report.controller;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.clubee.server.common.config.SecurityConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.ProblemFactory;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.common.security.ProblemAccessDeniedHandler;
import com.clubee.server.common.security.ProblemAuthenticationEntryPoint;
import com.clubee.server.common.security.ProblemResponseWriter;
import com.clubee.server.common.security.SessionAuthenticator;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.report.api.ReportPeriods;
import com.clubee.server.modules.report.dto.ClubHistoryEntryResponse;
import com.clubee.server.modules.report.service.ClubHistoryService;
import com.clubee.server.modules.report.service.ClubReportPeriodService;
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

@WebMvcTest(controllers = { ClubReportPeriodController.class, MyClubHistoryController.class })
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class,
	SessionAuthenticator.class})
class ClubReportControllerTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final CurrentUser USER = new CurrentUser(UUID.randomUUID(), "USER");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private ClubReportPeriodService periodService;

	@MockitoBean
	private ClubHistoryService historyService;

	@Test
	void periodsNeedSession() throws Exception {
		mockMvc.perform(get("/api/v1/clubs/{clubId}/report-periods", CLUB_ID)).andExpect(status().isUnauthorized());
	}

	@Test
	void historyNeedsSession() throws Exception {
		mockMvc.perform(get("/api/v1/me/club-history")).andExpect(status().isUnauthorized());
	}

	@Test
	void periodsOrProblem() throws Exception {
		when(periodService.periods(CLUB_ID, USER.id())).thenReturn(new ReportPeriods(List.of(), List.of(),
			List.of()));
		mockMvc.perform(get("/api/v1/clubs/{clubId}/report-periods", CLUB_ID).with(user()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.months").isArray());

		UUID other = UUID.randomUUID();
		when(periodService.periods(other, USER.id())).thenThrow(new BusinessException(ErrorCode.FORBIDDEN)
			.withDetail("error.report.forbidden.periods"));
		mockMvc.perform(get("/api/v1/clubs/{clubId}/report-periods", other).with(user()))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.detail").value("Chỉ ban chủ nhiệm, trưởng ban và phó ban xem được báo cáo."));
	}

	@Test
	void historyListsClubsWithNullableFields() throws Exception {
		when(historyService.history(USER.id())).thenReturn(List.of(new ClubHistoryEntryResponse(CLUB_ID,
			"CLB Guitar", MemberStatus.LEFT, null, LocalDate.of(2025, 9, 1), LocalDate.of(2026, 1, 10))));

		mockMvc.perform(get("/api/v1/me/club-history").with(user()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].clubName").value("CLB Guitar"))
			.andExpect(jsonPath("$[0].status").value("LEFT"))
			.andExpect(jsonPath("$[0].departmentName").value(nullValue()))
			.andExpect(jsonPath("$[0].leftOn").value("2026-01-10"));
	}

	private static RequestPostProcessor user() {
		return authentication(new UsernamePasswordAuthenticationToken(USER, null, USER.authorities()));
	}

}
