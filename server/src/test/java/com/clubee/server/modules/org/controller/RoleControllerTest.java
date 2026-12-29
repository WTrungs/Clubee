package com.clubee.server.modules.org.controller;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.clubee.server.common.config.SecurityConfig;
import com.clubee.server.common.exception.ProblemFactory;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.common.security.ProblemAccessDeniedHandler;
import com.clubee.server.common.security.ProblemAuthenticationEntryPoint;
import com.clubee.server.common.security.ProblemResponseWriter;
import com.clubee.server.common.security.SessionAuthenticator;
import com.clubee.server.modules.org.service.RoleManagementService;
import com.clubee.server.modules.org.service.RoleQueryService;
import com.clubee.server.modules.org.dto.RoleListResponse;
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

@WebMvcTest(RoleController.class)
@Import({SecurityConfig.class, ProblemFactory.class, ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class, ProblemAccessDeniedHandler.class, SessionAuthenticator.class})
class RoleControllerTest {

	@Autowired private MockMvc mvc;
	@MockitoBean private RoleManagementService service;
	@MockitoBean private RoleQueryService queries;
	@MockitoBean private com.clubee.server.modules.org.service.RoleLifecycleService lifecycle;
	private final UUID clubId = UUID.randomUUID();

	@Test
	void listsRolesWithoutCsrfAndRejectsAnonymous() throws Exception {
		mvc.perform(get("/api/v1/clubs/{clubId}/roles", clubId))
			.andExpect(status().isUnauthorized());
		when(queries.list(eq(clubId), any()))
			.thenReturn(new RoleListResponse(List.of(), List.of(), List.of(),
				new RoleListResponse.Authority(null, null, null), List.of(), false));
		mvc.perform(get("/api/v1/clubs/{clubId}/roles", clubId).with(user()))
			.andExpect(status().isOk()).andExpect(jsonPath("$.roles").isArray())
			.andExpect(jsonPath("$.seesAll").value(false)).andExpect(jsonPath("$.authority.create").value(nullValue()));
	}

	@Test
	void rejectsAnonymousAndMissingCsrf() throws Exception {
		mvc.perform(post("/api/v1/clubs/{clubId}/roles", clubId).with(csrf()))
			.andExpect(status().isUnauthorized());
		mvc.perform(post("/api/v1/clubs/{clubId}/roles", clubId).with(user()))
			.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF"));
		verifyNoInteractions(service);
	}

	@Test
	void validatesRequest() throws Exception {
		mvc.perform(post("/api/v1/clubs/{clubId}/roles", clubId).with(user()).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"x\",\"color\":\"red\",\"level\":0}"))
			.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION"));
		mvc.perform(post("/api/v1/clubs/{clubId}/roles", clubId).with(user()).with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"Cố vấn\",\"color\":\"blue\",\"level\":3,\"scopeType\":\"INVALID\",\"permissions\":[]}"))
			.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION"));
		verifyNoInteractions(service);
	}

	@Test
	void roleUpdateRequiresCsrfAndValidVersionAndFields() throws Exception {
		var roleId = UUID.randomUUID();
		mvc.perform(patch("/api/v1/clubs/{clubId}/roles/{roleId}", clubId, roleId).with(user())
			.contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isForbidden());
		mvc.perform(patch("/api/v1/clubs/{clubId}/roles/{roleId}", clubId, roleId).with(user()).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isBadRequest());
		verifyNoInteractions(lifecycle);
	}

	@Test
	void roundTripsRoleDatesAndEditCapabilities() throws Exception {
		var roleId = UUID.randomUUID();
		var date = java.time.LocalDate.of(2026, 12, 28);
		when(lifecycle.update(eq(clubId), any(), eq(roleId), any())).thenReturn(
			new com.clubee.server.modules.org.dto.RoleResponse(roleId, "Advisor", "blue", 3,
				com.clubee.server.modules.org.entity.ScopeType.DEPARTMENT, null, List.of("MEM-01"), 0, false,
				null, java.time.Instant.parse("2026-12-28T00:00:00Z"), List.of("EDIT"), 1, date, null, true, true));
		mvc.perform(patch("/api/v1/clubs/{clubId}/roles/{roleId}", clubId, roleId).with(user()).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("""
				{"name":"Advisor","color":"blue","level":3,"scopeType":"DEPARTMENT","permissions":["MEM-01"],"version":0,"validFrom":"2026-12-28","validUntil":null}
				"""))
			.andExpect(status().isOk()).andExpect(jsonPath("$.validFrom").value("2026-12-28"))
			.andExpect(jsonPath("$.validUntil").value(nullValue())).andExpect(jsonPath("$.scopeEditable").value(true))
			.andExpect(jsonPath("$.periodEditable").value(true));
		var request = org.mockito.ArgumentCaptor.forClass(com.clubee.server.modules.org.dto.UpdateRoleRequest.class);
		org.mockito.Mockito.verify(lifecycle).update(eq(clubId), any(), eq(roleId), request.capture());
		org.assertj.core.api.Assertions.assertThat(request.getValue().validFrom()).isEqualTo(date);
		org.assertj.core.api.Assertions.assertThat(request.getValue().scopeType()).isEqualTo("DEPARTMENT");
	}

	private RequestPostProcessor user() {
		CurrentUser principal = new CurrentUser(UUID.randomUUID(), "USER");
		return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.authorities()));
	}
}
