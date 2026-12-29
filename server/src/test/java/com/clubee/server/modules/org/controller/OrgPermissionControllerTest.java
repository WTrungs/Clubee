package com.clubee.server.modules.org.controller;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.clubee.server.common.config.SecurityConfig;
import com.clubee.server.common.exception.ProblemFactory;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.common.security.ProblemAccessDeniedHandler;
import com.clubee.server.common.security.ProblemAuthenticationEntryPoint;
import com.clubee.server.common.security.ProblemResponseWriter;
import com.clubee.server.common.security.SessionAuthenticator;
import com.clubee.server.modules.org.dto.PermissionCatalogResponse;
import com.clubee.server.modules.org.service.OrgPermissionViewService;
import com.clubee.server.modules.org.service.PermissionGroupService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({OrgPermissionController.class, PermissionGroupController.class})
@Import({SecurityConfig.class, ProblemFactory.class, ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class, ProblemAccessDeniedHandler.class, SessionAuthenticator.class})
class OrgPermissionControllerTest {
	@Autowired MockMvc mvc;
	@MockitoBean OrgPermissionViewService views;
	@MockitoBean PermissionGroupService groups;

	@Test
	void catalogRequiresLoginAndGroupWritesRequireCsrfAndValidFields() throws Exception {
		mvc.perform(get("/api/v1/permission-catalog")).andExpect(status().isUnauthorized());
		var user = new CurrentUser(UUID.randomUUID(), "USER");
		var auth = UsernamePasswordAuthenticationToken.authenticated(user, null, user.authorities());
		when(views.catalog()).thenReturn(new PermissionCatalogResponse(List.of(), List.of()));
		mvc.perform(get("/api/v1/permission-catalog").with(authentication(auth)))
			.andExpect(status().isOk()).andExpect(jsonPath("$.permissions").isArray());
		mvc.perform(post("/api/v1/clubs/{clubId}/permission-groups", UUID.randomUUID()).with(authentication(auth))
			.contentType("application/json").content("{}"))
			.andExpect(status().isForbidden());
		mvc.perform(post("/api/v1/clubs/{clubId}/permission-groups", UUID.randomUUID()).with(authentication(auth)).with(csrf())
			.contentType("application/json").content("{}"))
			.andExpect(status().isBadRequest());
		verifyNoInteractions(groups);
	}
}
