package com.clubee.server.modules.account.controller;

import static org.mockito.ArgumentMatchers.any;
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
import com.clubee.server.modules.account.dto.PresidencyTransferView;
import com.clubee.server.modules.account.service.PresidencyTransferService;
import java.time.Instant;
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

@WebMvcTest(PresidencyTransferController.class)
@Import({SecurityConfig.class, ProblemFactory.class, ProblemResponseWriter.class, ProblemAuthenticationEntryPoint.class, ProblemAccessDeniedHandler.class})
class PresidencyTransferControllerTest {
	@Autowired MockMvc mvc;
	@MockitoBean PresidencyTransferService service;
	private final UUID club = UUID.randomUUID();
	private final UUID request = UUID.randomUUID();
	private final CurrentUser user = new CurrentUser(UUID.randomUUID(), "USER");
	private UsernamePasswordAuthenticationToken auth() { return new UsernamePasswordAuthenticationToken(user, null, user.authorities()); }

	@Test
	void requiresSessionAndCsrf() throws Exception {
		mvc.perform(get("/api/v1/admin/presidency-transfer-requests")).andExpect(status().isUnauthorized());
		mvc.perform(post("/api/v1/clubs/" + club + "/presidency-transfer-requests").with(authentication(auth())).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Lý do hợp lệ\"}"))
			.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF"));
	}

	@Test
	void validatesReasonAndSuccessor() throws Exception {
		mvc.perform(post("/api/v1/clubs/" + club + "/presidency-transfer-requests").with(authentication(auth())).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"   a  \"}"))
			.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION"));
		mvc.perform(post("/api/v1/admin/presidency-transfer-requests/" + request + "/completion").with(authentication(auth())).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isBadRequest());
	}

	@Test
	void returnsCreatedRequestAndMinimalCandidates() throws Exception {
		when(service.create(any(), any(), any())).thenReturn(new PresidencyTransferView(request, club, user.id(), "Lý do hợp lệ", "PENDING", Instant.now(), null, null, null));
		mvc.perform(post("/api/v1/clubs/" + club + "/presidency-transfer-requests").with(authentication(auth())).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Lý do hợp lệ\"}"))
			.andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("PENDING"));
		when(service.candidates(any(), any())).thenReturn(List.of(new PresidencyTransferService.Candidate(user.id(), "Thành viên thử nghiệm")));
		mvc.perform(get("/api/v1/admin/presidency-transfer-requests/" + request + "/candidates").with(authentication(auth())))
			.andExpect(status().isOk()).andExpect(jsonPath("$[0].accountId").value(user.id().toString()))
			.andExpect(jsonPath("$[0].fullName").value("Thành viên thử nghiệm")).andExpect(jsonPath("$[0].email").doesNotExist());
	}

	@Test
	void preservesPermissionAndConflictCodes() throws Exception {
		when(service.list(any())).thenThrow(new BusinessException(ErrorCode.ADMIN_ONLY));
		mvc.perform(get("/api/v1/admin/presidency-transfer-requests").with(authentication(auth())))
			.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ADMIN_ONLY"));
		when(service.complete(any(), any(), any())).thenThrow(new BusinessException(ErrorCode.VERSION_CONFLICT));
		mvc.perform(post("/api/v1/admin/presidency-transfer-requests/" + request + "/completion").with(authentication(auth())).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"accountId\":\"" + user.id() + "\"}"))
			.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
	}
}
