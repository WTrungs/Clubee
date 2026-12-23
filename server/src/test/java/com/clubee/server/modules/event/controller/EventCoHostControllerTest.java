package com.clubee.server.modules.event.controller;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.clubee.server.common.config.SecurityConfig;
import com.clubee.server.common.exception.ProblemFactory;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.common.security.ProblemAccessDeniedHandler;
import com.clubee.server.common.security.ProblemAuthenticationEntryPoint;
import com.clubee.server.common.security.ProblemResponseWriter;
import com.clubee.server.common.security.SessionAuthenticator;
import com.clubee.server.modules.event.service.EventCoHostService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(EventCoHostController.class)
@Import({SecurityConfig.class, ProblemFactory.class, ProblemAccessDeniedHandler.class,
	ProblemAuthenticationEntryPoint.class, ProblemResponseWriter.class, SessionAuthenticator.class})
class EventCoHostControllerTest {
	@Autowired MockMvc mvc;
	@MockitoBean EventCoHostService service;

	@Test
	void rejectsAnonymousAndWritesWithoutCsrfBeforeCallingService() throws Exception {
		UUID club = UUID.randomUUID();
		UUID event = UUID.randomUUID();
		mvc.perform(get("/api/v1/clubs/{clubId}/events/{eventId}/co-hosts", club, event)).andExpect(status().isUnauthorized());
		var principal = new CurrentUser(UUID.randomUUID(), "USER");
		var auth = UsernamePasswordAuthenticationToken.authenticated(principal, null, AuthorityUtils.createAuthorityList("ROLE_USER"));
		mvc.perform(post("/api/v1/clubs/{clubId}/events/{eventId}/co-hosts", club, event)
			.with(authentication(auth)).contentType("application/json").content("{}"))
			.andExpect(status().isForbidden());
		verifyNoInteractions(service);
	}
}
