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
import com.clubee.server.modules.statistics.service.MyReportService;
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

@WebMvcTest(controllers = MyReportController.class)
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class,
	SessionAuthenticator.class})
class MyReportControllerTest {

	private static final String CLUB_ID = UUID.randomUUID().toString();

	private static final CurrentUser USER = new CurrentUser(UUID.randomUUID(), "USER");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private MyReportService reportService;

	@Test
	void everyOperationNeedsSession() throws Exception {
		for (String path : List.of("/me/attendance", "/me/report", "/me/report/export")) {
			mockMvc.perform(get("/api/v1" + path).param("clubId", CLUB_ID)).andExpect(status().isUnauthorized());
		}
	}

	@Test
	void attendancePassesPeriodAndPage() throws Exception {
		mockMvc.perform(get("/api/v1/me/attendance").with(user()).param("clubId", CLUB_ID)
			.param("period", "MONTH").param("key", "2026-12").param("page", "2").param("size", "50"))
			.andExpect(status().isOk());
		verify(reportService).attendance(USER.id(), CLUB_ID, new ReportPeriodQuery("MONTH", "2026-12", null, null), 2,
			50);
	}

	@Test
	void attendanceDefaultsToFirstPageOfTwenty() throws Exception {
		mockMvc.perform(get("/api/v1/me/attendance").with(user()).param("clubId", CLUB_ID))
			.andExpect(status().isOk());
		verify(reportService).attendance(USER.id(), CLUB_ID, new ReportPeriodQuery(null, null, null, null), 0, 20);
	}

	@Test
	void reportPassesPeriod() throws Exception {
		mockMvc.perform(get("/api/v1/me/report").with(user()).param("clubId", CLUB_ID)
			.param("period", "CUSTOM").param("from", "2026-01-01").param("to", "2026-12-31"))
			.andExpect(status().isOk());
		verify(reportService).report(USER.id(), CLUB_ID,
			new ReportPeriodQuery("CUSTOM", null, "2026-01-01", "2026-12-31"));
	}

	@Test
	void exportPassesFormatAndPeriod() throws Exception {
		byte[] bytes = { 7, 8 };
		when(reportService.export(USER.id(), CLUB_ID, "pdf", new ReportPeriodQuery("MONTH", "2026-12", null, null)))
			.thenReturn(new ExportedFile(bytes, "bao-cao-ca-nhan-guitar-2026-12-18.pdf", "application/pdf"));

		mockMvc.perform(get("/api/v1/me/report/export").with(user()).param("clubId", CLUB_ID)
			.param("format", "pdf").param("period", "MONTH").param("key", "2026-12"))
			.andExpect(status().isOk())
			.andExpect(header().string("Content-Type", "application/pdf"))
			.andExpect(header().string("Cache-Control", "no-store"))
			.andExpect(header().string("Content-Disposition",
				"attachment; filename=\"bao-cao-ca-nhan-guitar-2026-12-18.pdf\"; "
				+ "filename*=UTF-8''bao-cao-ca-nhan-guitar-2026-12-18.pdf"))
			.andExpect(content().bytes(bytes));
	}

	private static RequestPostProcessor user() {
		return authentication(new UsernamePasswordAuthenticationToken(USER, null, USER.authorities()));
	}

}
