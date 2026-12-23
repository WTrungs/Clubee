package com.clubee.server.modules.attendance.controller;

import static org.mockito.ArgumentMatchers.any;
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
import com.clubee.server.common.exception.FieldErrors;
import com.clubee.server.common.exception.ProblemFactory;
import com.clubee.server.common.export.ExportFormat;
import com.clubee.server.common.export.ExportedFile;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.common.security.ProblemAccessDeniedHandler;
import com.clubee.server.common.security.ProblemAuthenticationEntryPoint;
import com.clubee.server.common.security.ProblemResponseWriter;
import com.clubee.server.common.security.SessionAuthenticator;
import com.clubee.server.modules.attendance.service.AttendanceExportService;
import com.clubee.server.modules.attendance.service.EventAttendanceService;
import com.clubee.server.modules.attendance.service.SessionAttendanceService;
import com.clubee.server.modules.attendance.service.SessionQrService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(controllers = {SessionAttendanceController.class, EventAttendanceController.class})
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class,
	SessionAuthenticator.class})
class AttendanceExportControllerTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID ACTIVITY_ID = UUID.randomUUID();

	private static final UUID USER_ID = UUID.randomUUID();

	private static final String SESSION_EXPORT = "/api/v1/clubs/{clubId}/sessions/{sessionId}/attendance/export";

	private static final String EVENT_EXPORT = "/api/v1/clubs/{clubId}/events/{eventId}/attendance/export";

	private static final byte[] CONTENT = {1, 2, 3};

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private AttendanceExportService exportService;

	@MockitoBean
	private SessionAttendanceService sessionAttendanceService;

	@MockitoBean
	private EventAttendanceService eventAttendanceService;

	@MockitoBean
	private SessionQrService qrService;

	@Test
	void sessionExportIsADownloadAndDefaultsToEveryone() throws Exception {
		when(exportService.exportSession(CLUB_ID, ACTIVITY_ID, USER_ID, "xlsx", "ALL"))
			.thenReturn(new ExportedFile(CONTENT, "diem-danh.xlsx", ExportFormat.XLSX.contentType()));

		mockMvc.perform(get(SESSION_EXPORT, CLUB_ID, ACTIVITY_ID).param("format", "xlsx").with(user()))
			.andExpect(status().isOk())
			.andExpect(content().contentType(ExportFormat.XLSX.contentType()))
			.andExpect(content().bytes(CONTENT))
			.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
			.andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
				"attachment; filename=\"diem-danh.xlsx\"; filename*=UTF-8''diem-danh.xlsx"));
	}

	@Test
	void eventExportPassesTheDayAndFilter() throws Exception {
		when(exportService.exportEvent(CLUB_ID, ACTIVITY_ID, USER_ID, "2026-12-22", "pdf", "ABSENT"))
			.thenReturn(new ExportedFile(CONTENT, "diem-danh.pdf", ExportFormat.PDF.contentType()));

		mockMvc.perform(get(EVENT_EXPORT, CLUB_ID, ACTIVITY_ID)
				.param("format", "pdf").param("status", "ABSENT").param("day", "2026-12-22").with(user()))
			.andExpect(status().isOk())
			.andExpect(content().contentType(ExportFormat.PDF.contentType()))
			.andExpect(content().bytes(CONTENT));
	}

	@Test
	void errorsKeepTheirCodeAndFieldMessages() throws Exception {
		when(exportService.exportSession(any(), any(), any(), any(), any()))
			.thenThrow(new BusinessException(ErrorCode.FORBIDDEN)
				.withDetail("error.attendance.forbidden.sessionExport"));
		mockMvc.perform(get(SESSION_EXPORT, CLUB_ID, ACTIVITY_ID).param("format", "xlsx").with(user()))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"))
			.andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("ban chủ nhiệm")));

		when(exportService.exportEvent(any(), any(), any(), any(), any(), any())).thenAnswer(invocation -> {
			new FieldErrors().add("format", "validation.export.format")
				.add("status", "validation.attendance.exportFilter").throwIfAny();
			return null;
		});
		mockMvc.perform(get(EVENT_EXPORT, CLUB_ID, ACTIVITY_ID).param("status", "LATE").with(user()))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION"))
			.andExpect(jsonPath("$.errors.length()").value(2))
			.andExpect(jsonPath("$.errors[?(@.field == 'format')].message")
				.value("Chọn định dạng xuất xlsx hoặc pdf."))
			.andExpect(jsonPath("$.errors[?(@.field == 'status')].message").value("Chọn Có mặt, Vắng hoặc Tất cả."));
	}

	@Test
	void anonymousIsRejected() throws Exception {
		mockMvc.perform(get(SESSION_EXPORT, CLUB_ID, ACTIVITY_ID).param("format", "xlsx"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
		mockMvc.perform(get(EVENT_EXPORT, CLUB_ID, ACTIVITY_ID).param("format", "xlsx"))
			.andExpect(status().isUnauthorized());
		verifyNoInteractions(exportService);
	}

	private static RequestPostProcessor user() {
		CurrentUser principal = new CurrentUser(USER_ID, "USER");
		return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.authorities()));
	}

}
