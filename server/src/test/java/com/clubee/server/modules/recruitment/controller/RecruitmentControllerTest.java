package com.clubee.server.modules.recruitment.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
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
import com.clubee.server.modules.recruitment.service.RecruitmentService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(RecruitmentController.class)
@Import({SecurityConfig.class, ProblemFactory.class, ProblemResponseWriter.class,
    ProblemAuthenticationEntryPoint.class, ProblemAccessDeniedHandler.class, SessionAuthenticator.class})
class RecruitmentControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean RecruitmentService service;

    @Test
    void earlyClosureRequiresAuthenticationCsrfAndValidReason() throws Exception {
        var path = "/api/v1/clubs/" + UUID.randomUUID() + "/recruitments/" + UUID.randomUUID() + "/transitions";
        var user = new CurrentUser(UUID.randomUUID(), "USER");
        var auth = UsernamePasswordAuthenticationToken.authenticated(user, null, user.authorities());
        mvc.perform(post(path).with(csrf()).contentType("application/json").content("{\"action\":\"EARLY_CLOSE\",\"version\":0,\"reason\":\"Dừng tuyển\"}"))
            .andExpect(status().isUnauthorized());
        mvc.perform(post(path).with(authentication(auth)).contentType("application/json").content("{\"action\":\"EARLY_CLOSE\",\"version\":0,\"reason\":\"Dừng tuyển\"}"))
            .andExpect(status().isForbidden());
        mvc.perform(post(path).with(authentication(auth)).with(csrf()).contentType("application/json").content("{\"action\":\"EARLY_CLOSE\",\"version\":0,\"reason\":\"abc\"}"))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void returnsUnavailableApplicationSourceAsVietnameseProblemDetail() throws Exception {
        var club = UUID.randomUUID();
        var recruitment = UUID.randomUUID();
        var user = new CurrentUser(UUID.randomUUID(), "USER");
        var auth = UsernamePasswordAuthenticationToken.authenticated(user, null, user.authorities());
        when(service.earlyClose(eq(club), eq(user.id()), eq(recruitment), any()))
            .thenThrow(new BusinessException(ErrorCode.RECRUITMENT_APPLICATIONS_UNAVAILABLE));
        mvc.perform(post("/api/v1/clubs/{club}/recruitments/{recruitment}/transitions", club, recruitment)
            .with(authentication(auth)).with(csrf()).contentType("application/json")
            .content("{\"action\":\"EARLY_CLOSE\",\"version\":0,\"reason\":\"Dừng tuyển\"}"))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.code").value("RECRUITMENT_APPLICATIONS_UNAVAILABLE"))
            .andExpect(jsonPath("$.detail").value("Chưa thể đóng sớm vì chưa có nguồn kiểm tra số đơn ứng tuyển."));
    }

    @Test
    void rejectsMissingOrUnsupportedTransitionAction() throws Exception {
        var user = new CurrentUser(UUID.randomUUID(), "USER");
        var auth = UsernamePasswordAuthenticationToken.authenticated(user, null, user.authorities());
        var path = "/api/v1/clubs/" + UUID.randomUUID() + "/recruitments/" + UUID.randomUUID() + "/transitions";
        for (String body : new String[] {"{\"version\":0,\"reason\":\"Dừng tuyển\"}", "{\"action\":\"CLOSE\",\"version\":0,\"reason\":\"Dừng tuyển\"}"}) {
            mvc.perform(post(path).with(authentication(auth)).with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(service);
    }

    @Test
    void assignmentUpdateRequiresAuthenticationAndCsrf() throws Exception {
        var user = new CurrentUser(UUID.randomUUID(), "USER");
        var auth = UsernamePasswordAuthenticationToken.authenticated(user, null, user.authorities());
        var path = "/api/v1/clubs/" + UUID.randomUUID() + "/recruitments/" + UUID.randomUUID();
        var body = "{\"judgeIds\":[],\"version\":0}";
        mvc.perform(patch(path).with(csrf()).contentType("application/json").content(body))
            .andExpect(status().isUnauthorized());
        mvc.perform(patch(path).with(authentication(auth)).contentType("application/json").content(body))
            .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void propagatesPermissionAndVersionErrorsForAssignmentUpdates() throws Exception {
        var user = new CurrentUser(UUID.randomUUID(), "USER");
        var auth = UsernamePasswordAuthenticationToken.authenticated(user, null, user.authorities());
        var path = "/api/v1/clubs/" + UUID.randomUUID() + "/recruitments/" + UUID.randomUUID();
        when(service.update(any(), eq(user.id()), any(), any()))
            .thenThrow(new BusinessException(ErrorCode.FORBIDDEN))
            .thenThrow(new BusinessException(ErrorCode.VERSION_CONFLICT));
        mvc.perform(patch(path).with(authentication(auth)).with(csrf()).contentType("application/json").content("{\"judgeIds\":[],\"version\":0}"))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(patch(path).with(authentication(auth)).with(csrf()).contentType("application/json").content("{\"judgeIds\":[],\"version\":0}"))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
    }
}
