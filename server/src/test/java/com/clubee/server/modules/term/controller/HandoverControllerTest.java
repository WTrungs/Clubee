package com.clubee.server.modules.term.controller;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.clubee.server.common.config.SecurityConfig;
import com.clubee.server.common.exception.ProblemFactory;
import com.clubee.server.common.security.*;
import com.clubee.server.modules.term.service.HandoverService;
import com.clubee.server.modules.term.service.HandoverReadService;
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

@WebMvcTest(HandoverController.class)
@Import({SecurityConfig.class, ProblemFactory.class, ProblemResponseWriter.class,
    ProblemAuthenticationEntryPoint.class, ProblemAccessDeniedHandler.class, SessionAuthenticator.class})
class HandoverControllerTest {
    private static final UUID CLUB = UUID.randomUUID();
    private static final UUID ID = UUID.randomUUID();
    @Autowired MockMvc mvc;
    @MockitoBean HandoverService service;
    @MockitoBean HandoverReadService reader;
    @MockitoBean com.clubee.server.modules.term.service.HandoverConfirmationService confirmations;
    @MockitoBean com.clubee.server.modules.term.service.HandoverCompletionService completion;

    @Test
    void completionRequiresAuthenticationAndCsrfAndPreservesEveryBlocker() throws Exception {
        String url = "/api/v1/clubs/{club}/handovers/{id}/transitions";
        mvc.perform(post(url, CLUB, ID).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isUnauthorized());
        mvc.perform(post(url, CLUB, ID).with(user()).contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isForbidden());
        verifyNoInteractions(completion);
        when(completion.complete(eq(CLUB), eq(ID), any(), any())).thenThrow(
            new com.clubee.server.common.exception.BusinessException(com.clubee.server.common.exception.ErrorCode.HANDOVER_BLOCKED)
                .withErrors(java.util.List.of(new com.clubee.server.common.exception.FieldErrorDetail("blockers", "Thiếu Chủ nhiệm."),
                    new com.clubee.server.common.exception.FieldErrorDetail("blockers", "Còn mục chờ xác nhận."))));
        mvc.perform(post(url, CLUB, ID).with(user()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"action\":\"COMPLETE\",\"version\":1}"))
            .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("HANDOVER_BLOCKED"))
            .andExpect(jsonPath("$.errors.length()").value(2))
            .andExpect(jsonPath("$.errors[0].field").value("blockers"))
            .andExpect(jsonPath("$.errors[1].field").value("blockers"));
    }

    @Test
    void requiresAuthenticationAndCsrf() throws Exception {
        mvc.perform(get("/api/v1/clubs/{club}/handovers/{id}", CLUB, ID)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/clubs/{club}/handovers", CLUB).with(user())
            .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        verifyNoInteractions(service, reader);
    }

    @Test
    void rejectsMissingTermsAndMalformedVersionWithoutSaving() throws Exception {
        mvc.perform(post("/api/v1/clubs/{club}/handovers", CLUB).with(user()).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/clubs/{club}/handovers/{id}/appointments", CLUB, ID).with(user()).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content("{\"appointments\":{}}")).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void passesStrictVersionAsMissingInsteadOfCoercingStrings() throws Exception {
        mvc.perform(put("/api/v1/clubs/{club}/handovers/{id}/appointments", CLUB, ID).with(user()).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content("{\"appointments\":[],\"version\":\"1\"}"))
            .andExpect(status().isOk());
        verify(service).save(eq(CLUB), eq(ID), any(), argThat(request -> request.version() == null));
    }

    @Test
    void defaultsCatalogueToFiftyAndPreservesFilters() throws Exception {
        when(reader.items(eq(CLUB), eq(ID), any(), eq("FUND"), eq("PENDING"), eq(0), eq(50)))
            .thenReturn(new com.clubee.server.common.response.PageResponse<>(java.util.List.of(), 0, 50, 0, 0));
        mvc.perform(get("/api/v1/clubs/{club}/handovers/{id}/items?kind=FUND&status=PENDING", CLUB, ID).with(user()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.size").value(50)).andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    void confirmationRoutesRequireAuthenticationAndCsrf() throws Exception {
        for (String route : java.util.List.of("confirmations", "substitute-confirmations")) {
            mvc.perform(post("/api/v1/clubs/{club}/handovers/{id}/{route}", CLUB, ID, route)
                .with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
            mvc.perform(post("/api/v1/clubs/{club}/handovers/{id}/{route}", CLUB, ID, route).with(user())
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        }
        verifyNoInteractions(confirmations);
    }

    @Test
    void routesConfirmationsWithoutCoercingVersionOrReason() throws Exception {
        for (String route : java.util.List.of("confirmations", "substitute-confirmations")) {
            mvc.perform(post("/api/v1/clubs/{club}/handovers/{id}/{route}", CLUB, ID, route).with(user()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"items\":[{\"version\":\"1\"}],\"reason\":123}"))
                .andExpect(status().isOk());
            verify(confirmations).confirm(eq(CLUB), eq(ID), any(), argThat(request ->
                request.body().path("items").get(0).path("version").isString()
                    && request.body().path("reason").isNumber()), eq(route.equals("substitute-confirmations")));
        }
    }

    private static RequestPostProcessor user() {
        return authentication(UsernamePasswordAuthenticationToken.authenticated(
            new CurrentUser(UUID.randomUUID(), "USER"), null, java.util.List.of()));
    }
}
