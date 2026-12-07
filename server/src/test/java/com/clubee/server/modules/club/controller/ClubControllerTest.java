package com.clubee.server.modules.club.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import com.clubee.server.modules.club.service.ClubDirectoryService;
import com.clubee.server.modules.club.service.ClubService;
import com.clubee.server.modules.club.service.ClubSettingsService;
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

@WebMvcTest(controllers = {ClubController.class, ClubSettingsController.class})
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class,
	SessionAuthenticator.class})
class ClubControllerTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private ClubService clubService;

	@MockitoBean
	private ClubSettingsService settingsService;

	@MockitoBean
	private ClubDirectoryService directoryService;

	@Test
	void anonymousIsRejected() throws Exception {
		mockMvc.perform(get("/api/v1/clubs"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
	}

	@Test
	void writeWithoutCsrfIsRejected() throws Exception {
		mockMvc.perform(post("/api/v1/clubs").with(user("USER")).contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("CSRF"));
	}

	@Test
	void adminIsRejectedOnEveryClubRoute() throws Exception {
		mockMvc.perform(get("/api/v1/clubs").with(user("ADMIN")))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("ADMIN_ACCOUNT"));
		mockMvc.perform(get("/api/v1/clubs/{clubId}/settings", CLUB_ID).with(user("ADMIN")))
			.andExpect(jsonPath("$.code").value("ADMIN_ACCOUNT"));
		mockMvc.perform(post("/api/v1/clubs").with(user("ADMIN")).with(csrf())
				.contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(jsonPath("$.code").value("ADMIN_ACCOUNT"));
		verifyNoInteractions(clubService, settingsService, directoryService);
	}

	@Test
	void createReportsInvalidFields() throws Exception {
		mockMvc.perform(post("/api/v1/clubs").with(user("USER")).with(csrf())
				.contentType(MediaType.APPLICATION_JSON).content("""
					{"name": "AB", "shortName": "C", "field": "", "description": "ngắn"}
					"""))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION"))
			.andExpect(jsonPath("$.errors.length()").value(4));
		verifyNoInteractions(clubService);
	}

	@Test
	void businessErrorsKeepTheirDetail() throws Exception {
		when(clubService.get(any(), any())).thenThrow(new BusinessException(ErrorCode.CLUB_NOT_FOUND));
		when(clubService.update(any(), any(), any()))
			.thenThrow(new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.club.forbidden.profile"));

		mockMvc.perform(get("/api/v1/clubs/{clubId}", CLUB_ID).with(user("USER")))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("CLUB_NOT_FOUND"));
		mockMvc.perform(patch("/api/v1/clubs/{clubId}", CLUB_ID).with(user("USER")).with(csrf())
				.contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.detail").value("Chỉ ban chủ nhiệm được sửa hồ sơ CLB."));
	}

	private static RequestPostProcessor user(String accountType) {
		CurrentUser principal = new CurrentUser(UUID.randomUUID(), accountType);
		return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.authorities()));
	}

}
