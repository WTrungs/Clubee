package com.clubee.server.modules.audit.controller;

import static org.mockito.Mockito.verify;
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
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.common.security.ProblemAccessDeniedHandler;
import com.clubee.server.common.security.ProblemAuthenticationEntryPoint;
import com.clubee.server.common.security.ProblemResponseWriter;
import com.clubee.server.common.security.SessionAuthenticator;
import com.clubee.server.modules.audit.api.AuditObjectType;
import com.clubee.server.modules.audit.dto.AuditLogEntryResponse;
import com.clubee.server.modules.audit.dto.PersonRefResponse;
import com.clubee.server.modules.audit.service.AuditLogFilter;
import com.clubee.server.modules.audit.service.AuditLogService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(controllers = AuditLogController.class)
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class,
	SessionAuthenticator.class})
class AuditLogControllerTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final CurrentUser USER = new CurrentUser(UUID.randomUUID(), "USER");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private AuditLogService auditLogService;

	@Test
	void logsNeedSession() throws Exception {
		mockMvc.perform(get("/api/v1/clubs/{clubId}/audit-logs", CLUB_ID)).andExpect(status().isUnauthorized());
	}

	@Test
	void listPassesFiltersWithDefaultPage() throws Exception {
		AuditLogFilter filter = new AuditLogFilter("a1", "TRANSACTION", "o1", "2026-12-01", "2026-12-31");
		when(auditLogService.list(CLUB_ID, USER.id(), filter, 0, 50)).thenReturn(new PageResponse<>(List.of(
			new AuditLogEntryResponse(UUID.randomUUID(), Instant.parse("2026-12-18T03:00:00Z"),
				new PersonRefResponse(USER.id(), "Lê Chủ Nhiệm"), "CREATE_TRANSACTION", AuditObjectType.TRANSACTION,
				"o1", "Khoản chi", null, Map.of("status", "PROPOSED"), null, Map.of())), 0, 50, 1, 1));

		mockMvc.perform(get("/api/v1/clubs/{clubId}/audit-logs", CLUB_ID).with(user()).param("actorId", "a1")
			.param("objectType", "TRANSACTION").param("objectId", "o1").param("from", "2026-12-01")
			.param("to", "2026-12-31"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content[0].actor.fullName").value("Lê Chủ Nhiệm"))
			.andExpect(jsonPath("$.content[0].before").isEmpty())
			.andExpect(jsonPath("$.content[0].after.status").value("PROPOSED"))
			.andExpect(jsonPath("$.size").value(50));
	}

	@Test
	void forbiddenComesBackAsProblem() throws Exception {
		AuditLogFilter none = new AuditLogFilter(null, null, null, null, null);
		when(auditLogService.list(CLUB_ID, USER.id(), none, 2, 20)).thenThrow(
			new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.audit.forbidden.view"));

		mockMvc.perform(get("/api/v1/clubs/{clubId}/audit-logs", CLUB_ID).with(user()).param("page", "2")
			.param("size", "20"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"))
			.andExpect(jsonPath("$.detail").value("Chỉ ban chủ nhiệm được xem nhật ký thao tác."));
	}

	@Test
	void exportDownloadsFileWithoutCaching() throws Exception {
		byte[] bytes = { 1, 2, 3 };
		when(auditLogService.export(CLUB_ID, USER.id(), "xlsx", new AuditLogFilter(null, "CLUB", null, null, null)))
			.thenReturn(new ExportedFile(bytes, "nhat-ky-clb-guitar-2026-12-18.xlsx",
				"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));

		mockMvc.perform(get("/api/v1/clubs/{clubId}/audit-logs/export", CLUB_ID).with(user())
			.param("format", "xlsx").param("objectType", "CLUB"))
			.andExpect(status().isOk())
			.andExpect(header().string("Cache-Control", "no-store"))
			.andExpect(header().string("Content-Disposition",
				"attachment; filename=\"nhat-ky-clb-guitar-2026-12-18.xlsx\"; "
					+ "filename*=UTF-8''nhat-ky-clb-guitar-2026-12-18.xlsx"))
			.andExpect(content().bytes(bytes));
	}

	@Test
	void actorsPassKeyword() throws Exception {
		when(auditLogService.actors(CLUB_ID, USER.id(), "an"))
			.thenReturn(List.of(new PersonRefResponse(USER.id(), "Nguyễn Văn An")));

		mockMvc.perform(get("/api/v1/clubs/{clubId}/audit-log-actors", CLUB_ID).with(user()).param("q", "an"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].fullName").value("Nguyễn Văn An"));
		verify(auditLogService).actors(CLUB_ID, USER.id(), "an");
	}

	private static RequestPostProcessor user() {
		return authentication(new UsernamePasswordAuthenticationToken(USER, null, USER.authorities()));
	}

}
