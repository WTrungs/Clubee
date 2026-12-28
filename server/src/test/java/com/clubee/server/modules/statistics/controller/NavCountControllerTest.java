package com.clubee.server.modules.statistics.controller;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.clubee.server.common.config.SecurityConfig;
import com.clubee.server.common.exception.ProblemFactory;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.common.security.ProblemAccessDeniedHandler;
import com.clubee.server.common.security.ProblemAuthenticationEntryPoint;
import com.clubee.server.common.security.ProblemResponseWriter;
import com.clubee.server.common.security.SessionAuthenticator;
import com.clubee.server.modules.statistics.dto.NavCountsResponse;
import com.clubee.server.modules.statistics.service.NavCountService;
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

@WebMvcTest(controllers = NavCountController.class)
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class,
	SessionAuthenticator.class})
class NavCountControllerTest {

	private static final UUID CLUB_ID = UUID.fromString("0d5c1f0e-6a0b-4d0e-9a53-3c2b1a090807");

	private static final CurrentUser USER = new CurrentUser(UUID.randomUUID(), "USER");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private NavCountService navCountService;

	@Test
	void needsSession() throws Exception {
		mockMvc.perform(get("/api/v1/me/nav-counts")).andExpect(status().isUnauthorized());
	}

	@Test
	void returnsEveryFieldOfTheContract() throws Exception {
		when(navCountService.countsOf(USER.id(), CLUB_ID.toString())).thenReturn(new NavCountsResponse(
			new NavCountsResponse.Items(6, 5, 4, 3, 2, 11, 7, 8, 9),
			List.of(new NavCountsResponse.ClubTotal(CLUB_ID, 46)),
			new NavCountsResponse.Detail(1, 2, 3, 4, 1, 2, 5, 6)));

		mockMvc.perform(get("/api/v1/me/nav-counts").with(user()).param("clubId", CLUB_ID.toString()))
			.andExpect(status().isOk())
			.andExpect(content().json("""
				{
					"items": {"members": 6, "events": 5, "sessions": 4, "tasks": 3, "assets": 2, "finance": 11,
						"recruitments": 7, "terms": 8, "myTasks": 9},
					"clubs": [{"clubId": "0d5c1f0e-6a0b-4d0e-9a53-3c2b1a090807", "total": 46}],
					"detail": {"joinRequests": 1, "leaveRequests": 2, "backlog": 3, "eventApprovals": 4,
						"coHostInvites": 1, "loans": 2, "generalFund": 5, "eventFunds": 6}
				}
				""", JsonCompareMode.STRICT));
	}

	@Test
	void clubIsOptionalAndNeverRejected() throws Exception {
		NavCountsResponse nothing = new NavCountsResponse(new NavCountsResponse.Items(0, 0, 0, 0, 0, 0, 0, 0, 0),
			List.of(), new NavCountsResponse.Detail(0, 0, 0, 0, 0, 0, 0, 0));
		when(navCountService.countsOf(USER.id(), null)).thenReturn(nothing);
		when(navCountService.countsOf(USER.id(), "khong-phai-ma")).thenReturn(nothing);

		mockMvc.perform(get("/api/v1/me/nav-counts").with(user())).andExpect(status().isOk());
		mockMvc.perform(get("/api/v1/me/nav-counts").with(user()).param("clubId", "khong-phai-ma"))
			.andExpect(status().isOk());
	}

	private static RequestPostProcessor user() {
		return authentication(UsernamePasswordAuthenticationToken.authenticated(USER, null, List.of()));
	}

}
