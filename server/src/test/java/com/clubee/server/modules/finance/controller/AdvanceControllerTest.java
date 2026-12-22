package com.clubee.server.modules.finance.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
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
import com.clubee.server.modules.finance.dto.CloseAdvanceRequest;
import com.clubee.server.modules.finance.dto.SettlementLineDecisionRequest;
import com.clubee.server.modules.finance.service.AdvanceFilter;
import com.clubee.server.modules.finance.service.AdvanceService;
import com.clubee.server.modules.finance.service.AdvanceTransitions;
import java.util.List;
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

@WebMvcTest(controllers = AdvanceController.class)
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class,
	SessionAuthenticator.class})
class AdvanceControllerTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID ADVANCE_ID = UUID.randomUUID();

	private static final CurrentUser USER = new CurrentUser(UUID.randomUUID(), "USER");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private AdvanceService advanceService;

	@MockitoBean
	private AdvanceTransitions advanceTransitions;

	@Test
	void listPassesFilters() throws Exception {
		mockMvc.perform(get("/api/v1/clubs/{clubId}/advances", CLUB_ID).with(user())
			.param("status", "DISBURSED").param("status", "PARTIALLY_SETTLED").param("overdue", "true")
			.param("q", "loa"))
			.andExpect(status().isOk());
		verify(advanceService).list(CLUB_ID, USER.id(),
			new AdvanceFilter(null, List.of("DISBURSED", "PARTIALLY_SETTLED"), false, true, "loa"), 0, 20);
	}

	@Test
	void proposeAndSubmitLineReturnCreated() throws Exception {
		mockMvc.perform(post("/api/v1/clubs/{clubId}/advances", CLUB_ID).with(user()).with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"fundId\": \"f\", \"amount\": 1000, \"purpose\": \"Mua loa\", \"category\": \"EQUIPMENT\","
				+ " \"settleBy\": \"2026-12-30\"}"))
			.andExpect(status().isCreated());
		verify(advanceService).propose(eq(CLUB_ID), eq(USER.id()), any());

		mockMvc.perform(post("/api/v1/clubs/{clubId}/advances/{advanceId}/settlement-lines", CLUB_ID, ADVANCE_ID)
			.with(user()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"amount\": 1000, \"description\": \"Mua loa\", \"spentOn\": \"2026-12-18\","
				+ " \"attachmentIds\": [\"a\"], \"version\": 2}"))
			.andExpect(status().isCreated());
		verify(advanceTransitions).submitLine(eq(CLUB_ID), eq(ADVANCE_ID), eq(USER.id()), any());
	}

	@Test
	void decisionAndClosurePassBodies() throws Exception {
		UUID lineId = UUID.randomUUID();
		mockMvc.perform(post("/api/v1/clubs/{clubId}/advances/{advanceId}/settlement-lines/{lineId}/decision",
			CLUB_ID, ADVANCE_ID, lineId).with(user()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"action\": \"CONFIRM\", \"version\": 4}"))
			.andExpect(status().isOk());
		verify(advanceTransitions).decideLine(CLUB_ID, ADVANCE_ID, lineId, USER.id(),
			new SettlementLineDecisionRequest("CONFIRM", null, 4L));

		when(advanceTransitions.close(CLUB_ID, ADVANCE_ID, USER.id(), new CloseAdvanceRequest(null, 5L)))
			.thenThrow(new BusinessException(ErrorCode.ADVANCE_HAS_PENDING_LINES, "1"));
		mockMvc.perform(post("/api/v1/clubs/{clubId}/advances/{advanceId}/closure", CLUB_ID, ADVANCE_ID)
			.with(user()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"version\": 5}"))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("ADVANCE_HAS_PENDING_LINES"));
	}

	@Test
	void transitionNeedsCsrf() throws Exception {
		mockMvc.perform(post("/api/v1/clubs/{clubId}/advances/{advanceId}/transitions", CLUB_ID, ADVANCE_ID)
			.with(user()).contentType(MediaType.APPLICATION_JSON).content("{\"action\": \"APPROVE\", \"version\": 1}"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("CSRF"));
	}

	private static RequestPostProcessor user() {
		return authentication(new UsernamePasswordAuthenticationToken(USER, null, USER.authorities()));
	}

}
