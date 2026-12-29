package com.clubee.server.modules.statistics.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.clubee.server.common.config.SecurityConfig;
import com.clubee.server.common.exception.ProblemFactory;
import com.clubee.server.common.export.ExportedFile;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.common.security.ProblemAccessDeniedHandler;
import com.clubee.server.common.security.ProblemAuthenticationEntryPoint;
import com.clubee.server.common.security.ProblemResponseWriter;
import com.clubee.server.common.security.SessionAuthenticator;
import com.clubee.server.modules.report.api.ReportPeriodQuery;
import com.clubee.server.modules.statistics.service.ClubReportService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(controllers = ClubReportController.class)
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
	private ClubReportService reportService;

	@Test
	void bothOperationsNeedSession() throws Exception {
		mockMvc.perform(get("/api/v1/clubs/{clubId}/club-report", CLUB_ID)).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/clubs/{clubId}/club-report/export", CLUB_ID))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void reportPassesPeriod() throws Exception {
		mockMvc.perform(get("/api/v1/clubs/{clubId}/club-report", CLUB_ID).with(user())
			.param("period", "CUSTOM").param("from", "2026-01-01").param("to", "2026-12-31"))
			.andExpect(status().isOk());
		verify(reportService).report(CLUB_ID, USER.id(),
			new ReportPeriodQuery("CUSTOM", null, "2026-01-01", "2026-12-31"));
	}

	@Test
	void exportPassesFormatAndPeriod() throws Exception {
		byte[] bytes = { 7, 8 };
		when(reportService.export(CLUB_ID, USER.id(), "xlsx", new ReportPeriodQuery("MONTH", "2026-12", null, null)))
			.thenReturn(new ExportedFile(bytes, "bao-cao-clb-guitar-2026-12-18.xlsx",
				"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));

		mockMvc.perform(get("/api/v1/clubs/{clubId}/club-report/export", CLUB_ID).with(user())
			.param("format", "xlsx").param("period", "MONTH").param("key", "2026-12"))
			.andExpect(status().isOk())
			.andExpect(header().string("Cache-Control", "no-store"))
			.andExpect(header().string("Content-Disposition",
				"attachment; filename=\"bao-cao-clb-guitar-2026-12-18.xlsx\"; "
				+ "filename*=UTF-8''bao-cao-clb-guitar-2026-12-18.xlsx"))
			.andExpect(content().bytes(bytes));
	}

	private static RequestPostProcessor user() {
		return authentication(new UsernamePasswordAuthenticationToken(USER, null, USER.authorities()));
	}

}
