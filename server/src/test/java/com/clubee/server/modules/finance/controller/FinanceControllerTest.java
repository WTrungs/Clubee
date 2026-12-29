package com.clubee.server.modules.finance.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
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
import com.clubee.server.modules.finance.dto.FileRefResponse;
import com.clubee.server.modules.finance.service.AttachmentService;
import com.clubee.server.modules.finance.service.FundService;
import com.clubee.server.modules.finance.service.TransactionFilter;
import com.clubee.server.modules.finance.service.TransactionService;
import com.clubee.server.modules.finance.service.TransactionTransitions;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(controllers = {FundController.class, TransactionController.class, AttachmentController.class})
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class,
	SessionAuthenticator.class})
class FinanceControllerTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final CurrentUser USER = new CurrentUser(UUID.randomUUID(), "USER");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private FundService fundService;

	@MockitoBean
	private TransactionService transactionService;

	@MockitoBean
	private TransactionTransitions transactionTransitions;

	@MockitoBean
	private AttachmentService attachmentService;

	@Test
	void anonymousIsRejected() throws Exception {
		mockMvc.perform(get("/api/v1/clubs/{clubId}/funds", CLUB_ID))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
	}

	@Test
	void createWithoutCsrfIsRejected() throws Exception {
		mockMvc.perform(post("/api/v1/clubs/{clubId}/transactions", CLUB_ID).with(user())
			.contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("CSRF"));
	}

	@Test
	void createReturnsCreated() throws Exception {
		mockMvc.perform(post("/api/v1/clubs/{clubId}/transactions", CLUB_ID).with(user()).with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
				{"fundId": "x", "type": "INCOME", "amount": 1000, "category": "SPONSORSHIP",
				 "description": "Tài trợ", "occurredOn": "2026-12-01", "attachmentIds": []}
				"""))
			.andExpect(status().isCreated());
		verify(transactionService).create(eq(CLUB_ID), eq(USER.id()), any());
	}

	@Test
	void listPassesRepeatedFilters() throws Exception {
		mockMvc.perform(get("/api/v1/clubs/{clubId}/transactions", CLUB_ID).with(user())
			.param("status", "PROPOSED").param("status", "APPROVED").param("type", "EXPENSE").param("mine", "true"))
			.andExpect(status().isOk());
		verify(transactionService).list(CLUB_ID, USER.id(), new TransactionFilter(null,
			List.of("PROPOSED", "APPROVED"), List.of("EXPENSE"), null, null, null, null, true), 0, 20);
	}

	@Test
	void businessErrorBecomesProblemDetail() throws Exception {
		when(transactionTransitions.transition(eq(CLUB_ID), any(), eq(USER.id()), any()))
			.thenThrow(new BusinessException(ErrorCode.SELF_APPROVAL));

		mockMvc.perform(post("/api/v1/clubs/{clubId}/transactions/{id}/transitions", CLUB_ID, UUID.randomUUID())
			.with(user()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"action\": \"APPROVE\", \"version\": 0}"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("SELF_APPROVAL"));
	}

	@Test
	void uploadAcceptsMultipartAndReturnsCreated() throws Exception {
		UUID fileId = UUID.randomUUID();
		when(attachmentService.upload(eq(CLUB_ID), eq(USER.id()), any()))
			.thenReturn(new FileRefResponse(fileId, "hoa-don.pdf", 8, "application/pdf"));

		mockMvc.perform(multipart("/api/v1/clubs/{clubId}/transaction-attachments", CLUB_ID)
			.file(new MockMultipartFile("file", "hoa-don.pdf", "application/pdf", "%PDF-1.7".getBytes()))
			.with(user()).with(csrf()))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.id").value(fileId.toString()))
			.andExpect(jsonPath("$.name").value("hoa-don.pdf"));
	}

	private static RequestPostProcessor user() {
		return authentication(new UsernamePasswordAuthenticationToken(USER, null, USER.authorities()));
	}

}
