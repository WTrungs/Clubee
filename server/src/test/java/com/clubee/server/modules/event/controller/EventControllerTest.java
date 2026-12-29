package com.clubee.server.modules.event.controller;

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
import com.clubee.server.modules.event.service.EventCandidateService;
import com.clubee.server.modules.event.service.EventService;
import com.clubee.server.modules.event.service.GuestPassService;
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

@WebMvcTest(controllers = {EventController.class, PublicEventController.class})
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class,
	SessionAuthenticator.class})
class EventControllerTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID EVENT_ID = UUID.randomUUID();

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private EventService eventService;

	@MockitoBean
	private EventCandidateService candidateService;

	@MockitoBean
	private GuestPassService guestPassService;

	@Test
	void clubEventRequiresAuthButPublicEventIsAccessible() throws Exception {
		mockMvc.perform(get("/api/v1/clubs/{clubId}/events", CLUB_ID))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

		when(guestPassService.getPublicEvent(EVENT_ID)).thenThrow(new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		mockMvc.perform(get("/api/v1/public/events/{eventId}", EVENT_ID))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("EVENT_NOT_FOUND"));
	}

	@Test
	void publicGuestPostRequiresCsrf() throws Exception {
		mockMvc.perform(post("/api/v1/public/events/{eventId}/guest-registrations", EVENT_ID)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("CSRF"));
		verifyNoInteractions(guestPassService);
	}

	@Test
	void createEventWithoutCsrfIsRejectedAndWithCsrfCallsService() throws Exception {
		mockMvc.perform(post("/api/v1/clubs/{clubId}/events", CLUB_ID)
				.with(user("USER"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("CSRF"));

		when(eventService.create(any(), any(), any())).thenThrow(new BusinessException(ErrorCode.VALIDATION));
		mockMvc.perform(post("/api/v1/clubs/{clubId}/events", CLUB_ID)
				.with(user("USER"))
				.with(csrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION"));
	}

	private static RequestPostProcessor user(String accountType) {
		CurrentUser principal = new CurrentUser(UUID.randomUUID(), accountType);
		return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.authorities()));
	}

}
