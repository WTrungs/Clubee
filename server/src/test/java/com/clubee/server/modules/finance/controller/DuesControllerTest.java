package com.clubee.server.modules.finance.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import com.clubee.server.modules.finance.dto.RecordDuesPaymentRequest;
import com.clubee.server.modules.finance.dto.SetDuesExemptionRequest;
import com.clubee.server.modules.finance.dto.UpdateDuesCampaignRequest;
import com.clubee.server.modules.finance.service.DuesCommands;
import com.clubee.server.modules.finance.service.DuesService;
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

@WebMvcTest(controllers = {DuesController.class, MyDuesController.class})
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class,
	SessionAuthenticator.class})
class DuesControllerTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID CAMPAIGN_ID = UUID.randomUUID();

	private static final UUID ITEM_ID = UUID.randomUUID();

	private static final CurrentUser USER = new CurrentUser(UUID.randomUUID(), "USER");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private DuesService duesService;

	@MockitoBean
	private DuesCommands duesCommands;

	@Test
	void myDuesNeedsSessionAndPassesClubFilter() throws Exception {
		mockMvc.perform(get("/api/v1/me/dues"))
			.andExpect(status().isUnauthorized());
		when(duesService.listMine(USER.id(), "club-1")).thenReturn(List.of());

		mockMvc.perform(get("/api/v1/me/dues").param("clubId", "club-1").with(user()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$").isArray());
		verify(duesService).listMine(USER.id(), "club-1");
	}

	@Test
	void itemListDefaultsToFiftyPerPage() throws Exception {
		mockMvc.perform(get("/api/v1/clubs/{clubId}/dues-campaigns/{campaignId}/items", CLUB_ID, CAMPAIGN_ID)
			.param("status", "UNPAID").param("q", "an").with(user()))
			.andExpect(status().isOk());
		verify(duesService).listItems(CLUB_ID, CAMPAIGN_ID, USER.id(), "UNPAID", "an", 0, 50);
	}

	@Test
	void writesNeedCsrf() throws Exception {
		mockMvc.perform(post("/api/v1/clubs/{clubId}/dues-campaigns/{campaignId}/closure", CLUB_ID, CAMPAIGN_ID)
			.with(user()).contentType(MediaType.APPLICATION_JSON).content("{\"version\": 0}"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("CSRF"));
	}

	@Test
	void openAndPaymentReturnCreated() throws Exception {
		mockMvc.perform(post("/api/v1/clubs/{clubId}/dues-campaigns", CLUB_ID).with(user()).with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\": \"Học kỳ 1\", \"amount\": 50000, \"dueOn\": \"2026-12-30\", \"exemptions\": []}"))
			.andExpect(status().isCreated());
		verify(duesCommands).open(eq(CLUB_ID), eq(USER.id()), any());

		mockMvc.perform(post("/api/v1/clubs/{clubId}/dues-campaigns/{campaignId}/items/{itemId}/payments", CLUB_ID,
			CAMPAIGN_ID, ITEM_ID).with(user()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"amount\": 20000, \"paidOn\": \"2026-12-18\", \"version\": 2}"))
			.andExpect(status().isCreated());
		verify(duesCommands).recordPayment(CLUB_ID, CAMPAIGN_ID, ITEM_ID, USER.id(),
			new RecordDuesPaymentRequest(20_000L, "2026-12-18", 2L));
	}

	@Test
	void updateAndExemptionPassBodies() throws Exception {
		mockMvc.perform(patch("/api/v1/clubs/{clubId}/dues-campaigns/{campaignId}", CLUB_ID, CAMPAIGN_ID)
			.with(user()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\": \"Kỳ mới\", \"version\": 3}"))
			.andExpect(status().isOk());
		verify(duesCommands).update(CLUB_ID, CAMPAIGN_ID, USER.id(),
			new UpdateDuesCampaignRequest("Kỳ mới", null, null, 3L));

		mockMvc.perform(put("/api/v1/clubs/{clubId}/dues-campaigns/{campaignId}/items/{itemId}/exemption", CLUB_ID,
			CAMPAIGN_ID, ITEM_ID).with(user()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"kind\": \"NONE\", \"version\": 1}"))
			.andExpect(status().isOk());
		verify(duesCommands).setExemption(CLUB_ID, CAMPAIGN_ID, ITEM_ID, USER.id(),
			new SetDuesExemptionRequest("NONE", null, null, 1L));
	}

	@Test
	void closedCampaignBecomesProblemDetail() throws Exception {
		when(duesCommands.close(eq(CLUB_ID), eq(CAMPAIGN_ID), eq(USER.id()), any()))
			.thenThrow(new BusinessException(ErrorCode.CAMPAIGN_CLOSED));

		mockMvc.perform(post("/api/v1/clubs/{clubId}/dues-campaigns/{campaignId}/closure", CLUB_ID, CAMPAIGN_ID)
			.with(user()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"version\": 4}"))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("CAMPAIGN_CLOSED"));
	}

	private static RequestPostProcessor user() {
		return authentication(new UsernamePasswordAuthenticationToken(USER, null, USER.authorities()));
	}

}
