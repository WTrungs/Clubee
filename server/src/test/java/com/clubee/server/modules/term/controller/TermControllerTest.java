package com.clubee.server.modules.term.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import com.clubee.server.modules.term.service.TermPreparationService;
import com.clubee.server.modules.term.dto.TermDetailResponse;
import com.clubee.server.modules.term.dto.CreateTermRequest;
import com.clubee.server.modules.account.api.PersonName;
import java.time.Instant;
import org.springframework.http.MediaType;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
	@MockitoBean private com.clubee.server.modules.term.service.TermHandoverMetadata handovers;

	@org.junit.jupiter.api.BeforeEach
	void metadata() {
		org.mockito.Mockito.lenient().when(handovers.list(any(), any(), any())).thenAnswer(call -> call.getArgument(2));
		org.mockito.Mockito.lenient().when(handovers.detail(any(), any(), any())).thenAnswer(call -> call.getArgument(2));
	}
	@MockitoBean private com.clubee.server.modules.term.service.TermHistoryService history;
	@MockitoBean private TermQueryService termQueryService;
	@MockitoBean private TermPreparationService preparation;
	@MockitoBean private com.clubee.server.modules.term.service.TermExtensionService extensions;

    @Test
    void exposesTypedOverviewAndPaginatedLedger() throws Exception {
        var term = UUID.randomUUID();
        var summary = new com.clubee.server.modules.term.api.TermHistoryData.Summary(term, "Nhiệm kỳ đã đóng",
            LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31), TermStatus.CLOSED);
        when(history.overview(CLUB_ID, term, VIEWER_ID)).thenReturn(new com.clubee.server.modules.term.api.TermHistoryData.Overview(
            summary, List.of(), List.of(), null, Instant.parse("2026-01-01T00:00:00Z")));
        when(history.ledger(CLUB_ID, term, VIEWER_ID, 0, 50)).thenReturn(new com.clubee.server.common.response.PageResponse<>(List.of(), 0, 50, 0, 0));
        mockMvc.perform(get("/api/v1/clubs/{clubId}/terms/{termId}/overview", CLUB_ID, term).with(user()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.term.id").value(term.toString()))
            .andExpect(jsonPath("$.board").isArray()).andExpect(jsonPath("$.capturedAt").isNotEmpty());
        mockMvc.perform(get("/api/v1/clubs/{clubId}/terms/{termId}/ledger", CLUB_ID, term).with(user()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.content").isArray()).andExpect(jsonPath("$.size").value(50));
    }

    @Test
    void unavailableHistoryKeepsItsProblemCode() throws Exception {
        var term = UUID.randomUUID();
        when(history.overview(CLUB_ID, term, VIEWER_ID)).thenThrow(new BusinessException(ErrorCode.TERM_HISTORY_UNAVAILABLE));
        mockMvc.perform(get("/api/v1/clubs/{clubId}/terms/{termId}/overview", CLUB_ID, term).with(user()))
            .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("TERM_HISTORY_UNAVAILABLE"));
    }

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

	@Test
	void createsAndReadsPreparingDetailWithSessionAndCsrf() throws Exception {
		var response = preparingResponse();
		when(preparation.create(eq(CLUB_ID), eq(VIEWER_ID), any())).thenReturn(response);
		mockMvc.perform(post("/api/v1/clubs/{clubId}/terms", CLUB_ID).with(user()).with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"Nhiệm kỳ mới\",\"startOn\":\"2027-01-01\",\"endOn\":\"2028-01-01\"}"))
			.andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("PREPARING"))
			.andExpect(jsonPath("$.createdBy.id").value(VIEWER_ID.toString()))
			.andExpect(jsonPath("$.departmentPlan").isArray()).andExpect(jsonPath("$.extensions").isEmpty());
		verify(preparation).create(CLUB_ID, VIEWER_ID, new CreateTermRequest("Nhiệm kỳ mới", "2027-01-01", "2028-01-01"));
		when(preparation.detail(CLUB_ID, response.id(), VIEWER_ID)).thenReturn(response);
		when(termQueryService.status(CLUB_ID, response.id(), VIEWER_ID)).thenReturn(TermStatus.PREPARING);
		mockMvc.perform(get("/api/v1/clubs/{clubId}/terms/{termId}", CLUB_ID, response.id()).with(user()))
			.andExpect(status().isOk()).andExpect(jsonPath("$.allowedActions[0]").value("EDIT"));
	}

	@Test
	void writesRequireSessionAndCsrf() throws Exception {
		mockMvc.perform(post("/api/v1/clubs/{clubId}/terms", CLUB_ID).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/v1/clubs/{clubId}/terms", CLUB_ID).with(user())
			.contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF"));
		mockMvc.perform(patch("/api/v1/clubs/{clubId}/terms/{termId}", CLUB_ID, UUID.randomUUID()).with(user())
			.contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}"))
			.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF"));
		verifyNoInteractions(preparation);
	}

	@Test
	void partialPatchAcceptsOmittedPlanAndRejectsMissingVersionOrMalformedRows() throws Exception {
		var response = preparingResponse();
		when(preparation.update(eq(CLUB_ID), eq(response.id()), eq(VIEWER_ID), any())).thenReturn(response);
		mockMvc.perform(patch("/api/v1/clubs/{clubId}/terms/{termId}", CLUB_ID, response.id()).with(user()).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Tên mới\",\"version\":0}"))
			.andExpect(status().isOk()).andExpect(jsonPath("$.id").value(response.id().toString()));
		mockMvc.perform(patch("/api/v1/clubs/{clubId}/terms/{termId}", CLUB_ID, response.id()).with(user()).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Tên mới\"}"))
			.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION"));
		mockMvc.perform(patch("/api/v1/clubs/{clubId}/terms/{termId}", CLUB_ID, response.id()).with(user()).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("{\"departmentPlan\":[null],\"version\":0}"))
			.andExpect(status().isBadRequest());
		mockMvc.perform(patch("/api/v1/clubs/{clubId}/terms/{termId}", CLUB_ID, response.id()).with(user()).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("{\"departmentPlan\":null,\"version\":0}"))
			.andExpect(status().isBadRequest());
	}

	@ParameterizedTest
	@CsvSource({"FORBIDDEN,403", "NOT_A_MEMBER,403", "TERM_NOT_FOUND,404", "VERSION_CONFLICT,409", "TERM_NOT_EDITABLE,422"})
	void preservesMutationBusinessErrors(ErrorCode code, int statusCode) throws Exception {
		UUID termId = UUID.randomUUID();
		when(preparation.update(eq(CLUB_ID), eq(termId), eq(VIEWER_ID), any()))
			.thenThrow(new BusinessException(code));
		mockMvc.perform(patch("/api/v1/clubs/{clubId}/terms/{termId}", CLUB_ID, termId).with(user()).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}"))
			.andExpect(status().is(statusCode)).andExpect(jsonPath("$.code").value(code.name()));
	}

	@Test
	void extensionRequiresSessionCsrfAndValidVersionAndReason() throws Exception {
		String path = "/api/v1/clubs/" + CLUB_ID + "/terms/" + UUID.randomUUID() + "/extensions";
		mockMvc.perform(post(path).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isUnauthorized());
		mockMvc.perform(post(path).with(user()).contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF"));
		for (String body : List.of("{}", "{\"endOn\":\"2027-01-01\",\"reason\":\"valid reason\"}",
			"{\"endOn\":\"2027-01-01\",\"reason\":\"valid reason\",\"version\":0.5}",
			"{\"endOn\":\"2027-01-01\",\"reason\":\"valid reason\",\"version\":\"0\"}",
			"{\"endOn\":\"2027-01-01\",\"reason\":12345,\"version\":0}",
			"{\"endOn\":\"2027-01-01\",\"reason\":\"valid reason\",\"version\":-1}",
			"{\"endOn\":\"2027-01-01\",\"reason\":\"    \u0020\",\"version\":0}")) {
			mockMvc.perform(post(path).with(user()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION"));
		}
		verifyNoInteractions(extensions);
	}

	@Test
	void returnsRunningDetailAndExtensionWithTypedHistory() throws Exception {
		UUID termId = UUID.randomUUID();
		var response = new TermDetailResponse(termId, "Nhiệm kỳ", LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 31),
			TermStatus.RUNNING, Instant.now(), new PersonName(VIEWER_ID, "Người gia hạn"), null, null, null, null,
			List.of(new com.clubee.server.modules.term.dto.TermExtensionResponse(LocalDate.of(2026, 12, 31),
				LocalDate.of(2027, 1, 31), "Lý do hợp lệ", new PersonName(VIEWER_ID, "Người gia hạn"), Instant.now(), 2)),
			2, List.of("EXTEND"), 1);
		when(extensions.extend(eq(CLUB_ID), eq(termId), eq(VIEWER_ID), any())).thenReturn(response);
		mockMvc.perform(post("/api/v1/clubs/{clubId}/terms/{termId}/extensions", CLUB_ID, termId).with(user()).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("{\"endOn\":\"2027-01-31\",\"reason\":\"  Lý do hợp lệ  \",\"version\":0}"))
			.andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1))
			.andExpect(jsonPath("$.extensions[0].movedPositions").value(2))
			.andExpect(jsonPath("$.extensions[0].extendedBy.id").value(VIEWER_ID.toString()));
		verify(extensions).extend(CLUB_ID, termId, VIEWER_ID,
			new com.clubee.server.modules.term.dto.ExtendTermRequest("2027-01-31", "Lý do hợp lệ", 0L));
		when(termQueryService.status(CLUB_ID, termId, VIEWER_ID)).thenReturn(TermStatus.RUNNING);
		when(extensions.detail(CLUB_ID, termId, VIEWER_ID)).thenReturn(response);
		mockMvc.perform(get("/api/v1/clubs/{clubId}/terms/{termId}", CLUB_ID, termId).with(user()))
			.andExpect(status().isOk()).andExpect(jsonPath("$.allowedActions[0]").value("EXTEND"));
	}

	@ParameterizedTest
	@CsvSource({"FORBIDDEN,403", "NOT_A_MEMBER,403", "TERM_NOT_FOUND,404", "VERSION_CONFLICT,409", "TERM_NOT_RUNNING,422", "ORG_DATA_INCONSISTENT,422"})
	void preservesExtensionBusinessErrors(ErrorCode code, int statusCode) throws Exception {
		UUID termId = UUID.randomUUID();
		when(extensions.extend(eq(CLUB_ID), eq(termId), eq(VIEWER_ID), any())).thenThrow(new BusinessException(code));
		mockMvc.perform(post("/api/v1/clubs/{clubId}/terms/{termId}/extensions", CLUB_ID, termId).with(user()).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("{\"endOn\":\"2027-01-31\",\"reason\":\"Lý do hợp lệ\",\"version\":0}"))
			.andExpect(status().is(statusCode)).andExpect(jsonPath("$.code").value(code.name()));
	}

	private static TermDetailResponse preparingResponse() {
		return new TermDetailResponse(UUID.randomUUID(), "Nhiệm kỳ mới", LocalDate.of(2027, 1, 1),
			LocalDate.of(2028, 1, 1), TermStatus.PREPARING, Instant.parse("2026-12-26T00:00:00Z"),
			new PersonName(VIEWER_ID, "Người thử nghiệm"), null, List.of(), null, null, List.of(), null, List.of("EDIT"), 0);
	}

	private static RequestPostProcessor user() {
		CurrentUser principal = new CurrentUser(VIEWER_ID, "USER");
		return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.authorities()));
	}

}
