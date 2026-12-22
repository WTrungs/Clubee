package com.clubee.server.modules.org.controller;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.clubee.server.common.config.SecurityConfig;
import com.clubee.server.common.exception.ProblemFactory;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.common.security.ProblemAccessDeniedHandler;
import com.clubee.server.common.security.ProblemAuthenticationEntryPoint;
import com.clubee.server.common.security.ProblemResponseWriter;
import com.clubee.server.common.security.SessionAuthenticator;
import com.clubee.server.modules.org.service.PersonnelHistoryService;
import com.clubee.server.modules.org.service.PositionQueryService;
import com.clubee.server.modules.org.service.PositionService;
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

@WebMvcTest(PositionController.class)
@Import({SecurityConfig.class, ProblemFactory.class, ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class, ProblemAccessDeniedHandler.class, SessionAuthenticator.class})
class PositionControllerTest {
	@Autowired MockMvc mvc;
	@MockitoBean PositionService service;
	@MockitoBean PositionQueryService queries;
	@MockitoBean PersonnelHistoryService history;
	private final UUID club = UUID.randomUUID();

	@Test
	void authenticationAndCsrfProtectWrites() throws Exception {
		mvc.perform(get("/api/v1/clubs/{club}/positions", club)).andExpect(status().isUnauthorized());
		mvc.perform(post("/api/v1/clubs/{club}/positions", club).with(user())).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF"));
		verifyNoInteractions(service, queries);
	}

	@Test
	void missingAssignmentAndRevocationFieldsAreRejected() throws Exception {
		mvc.perform(post("/api/v1/clubs/{club}/positions", club).with(user()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION"));
		mvc.perform(post("/api/v1/clubs/{club}/positions/{position}/revocation", club, UUID.randomUUID()).with(user()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"x\"}"))
			.andExpect(status().isBadRequest());
		verifyNoInteractions(service);
	}

	private RequestPostProcessor user() {
		var user = new CurrentUser(UUID.randomUUID(), "USER");
		return authentication(new UsernamePasswordAuthenticationToken(user, null, user.authorities()));
	}
}
