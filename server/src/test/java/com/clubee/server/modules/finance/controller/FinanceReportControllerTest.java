package com.clubee.server.modules.finance.controller;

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
import com.clubee.server.modules.finance.service.FinanceReportService;
import com.clubee.server.modules.finance.service.ReportQuery;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(controllers = FinanceReportController.class)
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class,
	SessionAuthenticator.class})
class FinanceReportControllerTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final CurrentUser USER = new CurrentUser(UUID.randomUUID(), "USER");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private FinanceReportService reportService;

	@Test
	void periodsNeedSession() throws Exception {
		mockMvc.perform(get("/api/v1/clubs/{clubId}/finance-report/periods", CLUB_ID))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void reportPassesQuery() throws Exception {
		mockMvc.perform(get("/api/v1/clubs/{clubId}/finance-report", CLUB_ID).with(user())
			.param("period", "CUSTOM").param("from", "2026-01-01").param("to", "2026-12-31")
			.param("category", "EQUIPMENT"))
			.andExpect(status().isOk());
		verify(reportService).report(CLUB_ID, USER.id(),
			new ReportQuery("CUSTOM", null, "2026-01-01", "2026-12-31", "EQUIPMENT", null));
	}

	@Test
	void exportPassesFormatAndQuery() throws Exception {
		byte[] bytes = { 7, 8 };
		when(reportService.export(CLUB_ID, USER.id(), "xlsx", new ReportQuery("MONTH", "2026-12", null, null,
			"FOOD", null))).thenReturn(new ExportedFile(bytes, "bao-cao-thu-chi-clb-2026-12-18.xlsx",
				"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));

		mockMvc.perform(get("/api/v1/clubs/{clubId}/finance-report/export", CLUB_ID).with(user())
			.param("format", "xlsx").param("period", "MONTH").param("key", "2026-12").param("category", "FOOD"))
			.andExpect(status().isOk())
			.andExpect(header().string("Cache-Control", "no-store"))
			.andExpect(header().string("Content-Disposition",
				"attachment; filename=\"bao-cao-thu-chi-clb-2026-12-18.xlsx\"; "
				+ "filename*=UTF-8''bao-cao-thu-chi-clb-2026-12-18.xlsx"))
			.andExpect(content().bytes(bytes));
	}

	@Test
	void unpaidDuesDefaultsToTwentyPerPage() throws Exception {
		mockMvc.perform(get("/api/v1/clubs/{clubId}/finance-report/unpaid-dues", CLUB_ID).with(user()))
			.andExpect(status().isOk());
		verify(reportService).unpaidDues(CLUB_ID, USER.id(), null, 0, 20);
	}

	private static RequestPostProcessor user() {
		return authentication(new UsernamePasswordAuthenticationToken(USER, null, USER.authorities()));
	}

}
