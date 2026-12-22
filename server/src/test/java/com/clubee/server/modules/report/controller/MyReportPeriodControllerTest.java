package com.clubee.server.modules.report.controller;

import static org.mockito.Mockito.verify;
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
import com.clubee.server.modules.report.api.ReportPeriodOption;
import com.clubee.server.modules.report.api.ReportPeriods;
import com.clubee.server.modules.report.service.ReportPeriodService;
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

@WebMvcTest(controllers = MyReportPeriodController.class)
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class,
	SessionAuthenticator.class})
class MyReportPeriodControllerTest {

	private static final String CLUB_ID = UUID.randomUUID().toString();

	private static final CurrentUser USER = new CurrentUser(UUID.randomUUID(), "USER");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private ReportPeriodService periodService;

	@Test
	void needsSession() throws Exception {
		mockMvc.perform(get("/api/v1/me/report-periods").param("clubId", CLUB_ID))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void returnsPeriodsOfClub() throws Exception {
		ReportPeriodOption month = new ReportPeriodOption("MONTH", "2026-12", "Tháng 12/2026",
			LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
		when(periodService.myPeriods(CLUB_ID, USER.id())).thenReturn(new ReportPeriods(List.of(month), List.of(),
			List.of()));

		mockMvc.perform(get("/api/v1/me/report-periods").param("clubId", CLUB_ID).with(user()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.months[0].kind").value("MONTH"))
			.andExpect(jsonPath("$.months[0].from").value("2026-12-01"))
			.andExpect(jsonPath("$.semesters").isEmpty());
		verify(periodService).myPeriods(CLUB_ID, USER.id());
	}

	@Test
	void outsiderGetsNotAMember() throws Exception {
		when(periodService.myPeriods("abc", USER.id())).thenThrow(new BusinessException(ErrorCode.NOT_A_MEMBER));

		mockMvc.perform(get("/api/v1/me/report-periods").param("clubId", "abc").with(user()))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("NOT_A_MEMBER"));
	}

	private static RequestPostProcessor user() {
		return authentication(new UsernamePasswordAuthenticationToken(USER, null, USER.authorities()));
	}

}
