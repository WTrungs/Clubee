package com.clubee.server.modules.task.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.clubee.server.common.config.SecurityConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.ProblemFactory;
import com.clubee.server.common.export.ExportFormat;
import com.clubee.server.common.export.ExportedFile;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.common.security.ProblemAccessDeniedHandler;
import com.clubee.server.common.security.ProblemAuthenticationEntryPoint;
import com.clubee.server.common.security.ProblemResponseWriter;
import com.clubee.server.common.security.SessionAuthenticator;
import com.clubee.server.modules.task.dto.TimelineExportRequest;
import com.clubee.server.modules.task.service.TaskService;
import com.clubee.server.modules.task.service.TaskWorkloadService;
import com.clubee.server.modules.task.service.TimelineExportService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(controllers = {TaskController.class, MyTaskController.class})
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class,
	SessionAuthenticator.class})
class TaskControllerTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private TaskService taskService;

	@MockitoBean
	private TaskWorkloadService workloadService;

	@MockitoBean
	private TimelineExportService timelineExportService;

	@Test
	void anonymousIsRejected() throws Exception {
		mockMvc.perform(get("/api/v1/me/tasks"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
		mockMvc.perform(get("/api/v1/clubs/{clubId}/tasks", CLUB_ID))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
	}

	@Test
	void createWithoutCsrfIsRejected() throws Exception {
		mockMvc.perform(post("/api/v1/clubs/{clubId}/tasks", CLUB_ID)
				.with(user("USER"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("CSRF"));
		verifyNoInteractions(taskService);
	}

	@Test
	void businessErrorsPreserveCode() throws Exception {
		when(taskService.get(any(), any(), any())).thenThrow(new BusinessException(ErrorCode.TASK_NOT_FOUND));
		mockMvc.perform(get("/api/v1/clubs/{clubId}/tasks/{taskId}", CLUB_ID, UUID.randomUUID()).with(user("USER")))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("TASK_NOT_FOUND"));
	}

	@Test
	void timelineExportIsADownloadWithTheFiltersOnScreen() throws Exception {
		UUID scopeId = UUID.randomUUID();
		UUID ownerId = UUID.randomUUID();
		byte[] content = {4, 5, 6};
		when(timelineExportService.export(any(), any(), any())).thenReturn(
			new ExportedFile(content, "timeline-cong-viec-2026-12-22.xlsx", ExportFormat.XLSX.contentType()));

		mockMvc.perform(get("/api/v1/clubs/{clubId}/task-timeline/export", CLUB_ID)
				.param("format", "xlsx").param("scopeType", "EVENT").param("scopeId", scopeId.toString())
				.param("from", "2026-12-01").param("to", "2026-12-14").param("status", "ALL")
				.param("ownerId", ownerId.toString()).param("overdue", "true").with(user("USER")))
			.andExpect(status().isOk())
			.andExpect(content().contentType(ExportFormat.XLSX.contentType()))
			.andExpect(content().bytes(content))
			.andExpect(header().string("Content-Disposition",
				org.hamcrest.Matchers.startsWith("attachment; filename=\"timeline-cong-viec-2026-12-22.xlsx\"")));
		mockMvc.perform(get("/api/v1/clubs/{clubId}/task-timeline/export", CLUB_ID).with(user("USER")))
			.andExpect(status().isOk());

		verify(timelineExportService).export(eq(CLUB_ID), any(), eq(new TimelineExportRequest(
			"xlsx", "EVENT", scopeId, "2026-12-01", "2026-12-14", "ALL", ownerId, true)));
		verify(timelineExportService).export(eq(CLUB_ID), any(), eq(new TimelineExportRequest(
			null, null, null, null, null, "OPEN", null, false)));
	}

	@Test
	void timelineExportRejectsAnonymousAndKeepsFieldErrors() throws Exception {
		mockMvc.perform(get("/api/v1/clubs/{clubId}/task-timeline/export", CLUB_ID))
			.andExpect(status().isUnauthorized());
		when(timelineExportService.export(any(), any(), any())).thenThrow(new BusinessException(ErrorCode.VALIDATION)
			.withDetail("error.task.timeline.format").withFieldError("format", "validation.task.timeline.format"));
		mockMvc.perform(get("/api/v1/clubs/{clubId}/task-timeline/export", CLUB_ID)
				.param("format", "pdf").with(user("USER")))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION"))
			.andExpect(jsonPath("$.detail").value("Timeline chỉ xuất được Excel."))
			.andExpect(jsonPath("$.errors[0].message").value("Chọn xlsx."));
	}

	private static RequestPostProcessor user(String accountType) {
		CurrentUser principal = new CurrentUser(UUID.randomUUID(), accountType);
		return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.authorities()));
	}

}
