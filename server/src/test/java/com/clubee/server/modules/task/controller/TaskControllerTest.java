package com.clubee.server.modules.task.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import com.clubee.server.modules.task.service.TaskService;
import com.clubee.server.modules.task.service.TaskWorkloadService;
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

	private static RequestPostProcessor user(String accountType) {
		CurrentUser principal = new CurrentUser(UUID.randomUUID(), accountType);
		return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.authorities()));
	}

}
