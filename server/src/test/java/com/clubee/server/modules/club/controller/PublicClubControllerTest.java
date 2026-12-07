package com.clubee.server.modules.club.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.clubee.server.common.config.SecurityConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.ProblemFactory;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.ProblemAccessDeniedHandler;
import com.clubee.server.common.security.ProblemAuthenticationEntryPoint;
import com.clubee.server.common.security.ProblemResponseWriter;
import com.clubee.server.common.security.SessionAuthenticator;
import com.clubee.server.modules.club.service.ClubDirectoryService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = PublicClubController.class)
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class,
	SessionAuthenticator.class})
class PublicClubControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private ClubDirectoryService directoryService;

	@Test
	void publicRoutesNeedNoSession() throws Exception {
		when(directoryService.publicClubs(null, null, 0, 12)).thenReturn(new PageResponse<>(List.of(), 0, 12, 0, 0));
		when(directoryService.publicFields()).thenReturn(List.of("Nghệ thuật"));

		mockMvc.perform(get("/api/v1/public/clubs"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.size").value(12));
		mockMvc.perform(get("/api/v1/public/club-fields"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0]").value("Nghệ thuật"));
	}

	@Test
	void unknownClubReturnsNotFound() throws Exception {
		when(directoryService.publicProfile(any())).thenThrow(new BusinessException(ErrorCode.CLUB_NOT_FOUND));

		mockMvc.perform(get("/api/v1/public/clubs/{clubId}", UUID.randomUUID()))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("CLUB_NOT_FOUND"));
	}

}
