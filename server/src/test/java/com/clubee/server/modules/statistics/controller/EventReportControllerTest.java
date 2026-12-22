package com.clubee.server.modules.statistics.controller;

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
import com.clubee.server.modules.attendance.api.AttendanceTally;
import com.clubee.server.modules.attendance.api.EventDayTally;
import com.clubee.server.modules.statistics.dto.EventReportResponse;
import com.clubee.server.modules.statistics.service.EventReportService;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(controllers = EventReportController.class)
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class,
	SessionAuthenticator.class})
class EventReportControllerTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID EVENT_ID = UUID.randomUUID();

	private static final CurrentUser USER = new CurrentUser(UUID.randomUUID(), "USER");

	private static final String REPORT = "/api/v1/clubs/" + CLUB_ID + "/events/" + EVENT_ID + "/report";

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private EventReportService reportService;

	@Test
	void everyOperationNeedsSession() throws Exception {
		mockMvc.perform(get(REPORT)).andExpect(status().isUnauthorized());
		mockMvc.perform(get(REPORT + "/export").param("format", "xlsx")).andExpect(status().isUnauthorized());
	}

	@Test
	void reportKeepsHiddenPartsAsNull() throws Exception {
		EventReportResponse.TaskCounts none = new EventReportResponse.TaskCounts(0, 0, 0, 0, 0, 0);
		when(reportService.report(CLUB_ID, EVENT_ID, USER.id())).thenReturn(new EventReportResponse(
			new EventReportResponse.Registrations(null, 3, 1, 0, 2, 1, 1),
			List.of(new EventDayTally(LocalDate.of(2026, 12, 17), true, 2, AttendanceTally.of(1, 0, 0, 1))),
			new EventReportResponse.Tasks(none, List.of()), null,
			new EventReportResponse.Fund(200, 300, 100, null, null, 1)));

		mockMvc.perform(get(REPORT).with(user()))
			.andExpect(status().isOk())
			.andExpect(content().json("""
				{"registrations": {"capacity": null, "confirmed": 3, "waitlisted": 1, "reconfirmPending": 0,
				  "cancelled": 2, "guests": 1, "guestsCheckedIn": 1},
				 "attendance": [{"day": "2026-12-17", "closed": true, "expected": 2,
				  "tally": {"present": 1, "late": 0, "excused": 0, "absent": 1, "total": 2, "rate": 0.5}}],
				 "tasks": {"total": {"total": 0, "assigned": 0, "inProgress": 0, "pendingReview": 0, "done": 0,
				  "overdue": 0}, "subcommittees": []},
				 "staff": null,
				 "fund": {"balance": 200, "income": 300, "expense": 100, "pendingCount": null, "pendingAmount": null,
				  "openAdvanceCount": 1}}
				""", JsonCompareMode.STRICT));
	}

	@Test
	void missingEventIsReportedAsNotFound() throws Exception {
		when(reportService.report(CLUB_ID, EVENT_ID, USER.id()))
			.thenThrow(new BusinessException(ErrorCode.EVENT_NOT_FOUND));

		mockMvc.perform(get(REPORT).with(user()))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("EVENT_NOT_FOUND"));
	}

	@Test
	void exportPassesFormat() throws Exception {
		byte[] bytes = { 4, 5, 6 };
		when(reportService.export(CLUB_ID, EVENT_ID, USER.id(), "pdf"))
			.thenReturn(new ExportedFile(bytes, "bao-cao-su-kien-hoi-trai-2026-12-18.pdf", "application/pdf"));

		mockMvc.perform(get(REPORT + "/export").with(user()).param("format", "pdf"))
			.andExpect(status().isOk())
			.andExpect(header().string("Content-Type", "application/pdf"))
			.andExpect(header().string("Cache-Control", "no-store"))
			.andExpect(header().string("Content-Disposition",
				"attachment; filename=\"bao-cao-su-kien-hoi-trai-2026-12-18.pdf\"; "
				+ "filename*=UTF-8''bao-cao-su-kien-hoi-trai-2026-12-18.pdf"))
			.andExpect(content().bytes(bytes));
	}

	private static RequestPostProcessor user() {
		return authentication(new UsernamePasswordAuthenticationToken(USER, null, USER.authorities()));
	}

}
