package com.clubee.server.modules.term.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.dto.TermListItemResponse;
import com.clubee.server.modules.term.service.TermQueryService;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(controllers = TermController.class)
@Import({SecurityConfig.class, ProblemFactory.class, ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class, ProblemAccessDeniedHandler.class, SessionAuthenticator.class})
class TermControllerTest {

	private static final UUID CLUB_ID = UUID.randomUUID();
	private static final UUID VIEWER_ID = UUID.randomUUID();
	@Autowired private MockMvc mockMvc;
	@MockitoBean private TermQueryService termQueryService;

	@Test
	void anonymousIsRejected() throws Exception {
		mockMvc.perform(get("/api/v1/clubs/{clubId}/terms", CLUB_ID))
			.andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
		verifyNoInteractions(termQueryService);
	}

	@Test
	void returnsRawListWithOnlySummaryFields() throws Exception {
		UUID termId = UUID.randomUUID();
		when(termQueryService.list(CLUB_ID, VIEWER_ID)).thenReturn(List.of(new TermListItemResponse(termId,
			"Nhiệm kỳ 2026", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), TermStatus.RUNNING, 4, List.of())));
		mockMvc.perform(get("/api/v1/clubs/{clubId}/terms", CLUB_ID).with(user()))
			.andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].id").value(termId.toString()))
			.andExpect(jsonPath("$[0].name").value("Nhiệm kỳ 2026"))
			.andExpect(jsonPath("$[0].startOn").value("2026-01-01"))
			.andExpect(jsonPath("$[0].endOn").value("2026-12-31"))
			.andExpect(jsonPath("$[0].status").value("RUNNING"))
			.andExpect(jsonPath("$[0].version").value(4))
			.andExpect(jsonPath("$[0].allowedActions").isEmpty())
			.andExpect(jsonPath("$[0].departmentPlan").doesNotExist())
			.andExpect(jsonPath("$[0].extensions").doesNotExist());
		verify(termQueryService).list(CLUB_ID, VIEWER_ID);
	}

	@Test
	void returnsAnEmptyArray() throws Exception {
		when(termQueryService.list(CLUB_ID, VIEWER_ID)).thenReturn(List.of());
		mockMvc.perform(get("/api/v1/clubs/{clubId}/terms", CLUB_ID).with(user()))
			.andExpect(status().isOk()).andExpect(jsonPath("$").isArray()).andExpect(jsonPath("$").isEmpty());
	}

	@Test
	void accessDeniedKeepsProblemCode() throws Exception {
		when(termQueryService.list(CLUB_ID, VIEWER_ID)).thenThrow(new BusinessException(ErrorCode.NOT_A_MEMBER));
		mockMvc.perform(get("/api/v1/clubs/{clubId}/terms", CLUB_ID).with(user()))
			.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("NOT_A_MEMBER"));
	}

	@Test
	void invalidClubIdIsRejected() throws Exception {
		mockMvc.perform(get("/api/v1/clubs/not-a-uuid/terms").with(user())).andExpect(status().isBadRequest());
		verifyNoInteractions(termQueryService);
	}

	private static RequestPostProcessor user() {
		CurrentUser principal = new CurrentUser(VIEWER_ID, "USER");
		return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.authorities()));
	}

}
