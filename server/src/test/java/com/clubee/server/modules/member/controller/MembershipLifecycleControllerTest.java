package com.clubee.server.modules.member.controller;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.clubee.server.common.config.SecurityConfig;
import com.clubee.server.common.exception.ProblemFactory;
import com.clubee.server.common.security.*;
import com.clubee.server.modules.roster.controller.MyMembershipController;
import com.clubee.server.modules.roster.service.MyMembershipService;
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

@WebMvcTest(controllers = MyMembershipController.class)
@Import({SecurityConfig.class, ProblemFactory.class, ProblemResponseWriter.class, ProblemAuthenticationEntryPoint.class,
    ProblemAccessDeniedHandler.class, SessionAuthenticator.class})
class MembershipLifecycleControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean MyMembershipService service;
    private final UUID club = UUID.randomUUID();
    private final UUID actor = UUID.randomUUID();

    private RequestPostProcessor signedIn() {
        return authentication(new UsernamePasswordAuthenticationToken(new CurrentUser(actor, "USER"), null, List.of()));
    }

    @Test
    void rejectsAnonymousRequestsAndWritesWithoutCsrf() throws Exception {
        mvc.perform(get("/api/v1/clubs/" + club + "/my-membership")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/clubs/" + club + "/my-membership/leave-requests").with(signedIn())
            .contentType("application/json").content("{\"reason\":\"Đi công tác dài ngày\"}"))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF"));
        verifyNoInteractions(service);
    }

    @Test
    void rejectsMissingActionAndNegativeOrMissingVersions() throws Exception {
        var path = "/api/v1/clubs/" + club + "/my-membership/transitions";
        for (var body : List.of("{\"action\":\"RETURN\"}", "{\"action\":\"RETURN\",\"version\":-1}", "{\"version\":0}")) {
            mvc.perform(post(path).with(signedIn()).with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION"));
        }
        verifyNoInteractions(service);
    }
}
