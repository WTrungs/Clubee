package com.clubee.server.modules.account.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.clubee.server.common.config.SecurityConfig;
import com.clubee.server.common.exception.ProblemFactory;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.common.security.ProblemAccessDeniedHandler;
import com.clubee.server.common.security.ProblemAuthenticationEntryPoint;
import com.clubee.server.common.security.ProblemResponseWriter;
import com.clubee.server.common.security.SessionRevoker;
import com.clubee.server.modules.account.service.PasswordService;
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

@WebMvcTest(controllers = PasswordController.class)
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class})
class PasswordControllerTest {

	private static final String CHANGE = """
		{"currentPassword": "matkhau123", "newPassword": "matkhau456"}
		""";

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private PasswordService passwordService;

	@MockitoBean
	private SessionRevoker sessionRevoker;

	@Test
	void resetRequestNeedsNoSessionAndIsAccepted() throws Exception {
		mockMvc.perform(post("/api/v1/auth/password-reset-requests").with(csrf())
				.contentType(MediaType.APPLICATION_JSON).content("{\"email\": \"an@example.com\"}"))
			.andExpect(status().isAccepted());
		verify(passwordService).requestReset("an@example.com");
	}

	@Test
	void changeNeedsSession() throws Exception {
		mockMvc.perform(post("/api/v1/me/password").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(CHANGE))
			.andExpect(status().isUnauthorized());
		verifyNoInteractions(passwordService, sessionRevoker);
	}

	@Test
	void changeNeedsCsrfToken() throws Exception {
		mockMvc.perform(post("/api/v1/me/password").with(user(UUID.randomUUID()))
				.contentType(MediaType.APPLICATION_JSON).content(CHANGE))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("CSRF"));
		verifyNoInteractions(passwordService, sessionRevoker);
	}

	@Test
	void changeRejectsShortPassword() throws Exception {
		mockMvc.perform(post("/api/v1/me/password").with(user(UUID.randomUUID())).with(csrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"currentPassword\": \"matkhau123\", \"newPassword\": \"ngan\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("newPassword"));
		verifyNoInteractions(passwordService, sessionRevoker);
	}

	@Test
	void changeRevokesOtherSessions() throws Exception {
		UUID accountId = UUID.randomUUID();

		mockMvc.perform(post("/api/v1/me/password").with(user(accountId)).with(csrf())
				.contentType(MediaType.APPLICATION_JSON).content(CHANGE))
			.andExpect(status().isNoContent());

		verify(passwordService).change(eq(accountId), any());
		verify(sessionRevoker).revokeAllExcept(eq(accountId), any());
	}

	private static RequestPostProcessor user(UUID id) {
		CurrentUser user = new CurrentUser(id, "USER");
		return authentication(UsernamePasswordAuthenticationToken.authenticated(user, null, user.authorities()));
	}

}
