package com.clubee.server.modules.club.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.notNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
import com.clubee.server.modules.club.service.ClubImageService;
import com.clubee.server.modules.file.api.StoredFileContent;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(controllers = ClubImageController.class)
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class,
	SessionAuthenticator.class})
class ClubImageControllerTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final byte[] IMAGE = {1, 2, 3};

	private static final MockMultipartFile FILE = new MockMultipartFile("file", "logo.png", "image/png", IMAGE);

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private ClubImageService imageService;

	@ParameterizedTest
	@ValueSource(strings = {"logo", "cover"})
	void uploadNeedsSessionCsrfAndClubAccount(String image) throws Exception {
		mockMvc.perform(multipart("/api/v1/clubs/{clubId}/{image}", CLUB_ID, image).file(FILE).with(csrf()))
			.andExpect(status().isUnauthorized());
		mockMvc.perform(multipart("/api/v1/clubs/{clubId}/{image}", CLUB_ID, image).file(FILE).with(user("USER")))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("CSRF"));
		mockMvc.perform(multipart("/api/v1/clubs/{clubId}/{image}", CLUB_ID, image).file(FILE).with(user("ADMIN"))
				.with(csrf()))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("ADMIN_ACCOUNT"));
		verifyNoInteractions(imageService);
	}

	@Test
	void uploadPassesTheFileToItsOwnOperation() throws Exception {
		mockMvc.perform(multipart("/api/v1/clubs/{clubId}/logo", CLUB_ID).file(FILE).with(user("USER")).with(csrf()))
			.andExpect(status().isOk());
		verify(imageService).changeLogo(eq(CLUB_ID), any(), notNull());

		mockMvc.perform(multipart("/api/v1/clubs/{clubId}/cover", CLUB_ID).file(FILE).with(user("USER")).with(csrf()))
			.andExpect(status().isOk());
		verify(imageService).changeCover(eq(CLUB_ID), any(), notNull());
	}

	@Test
	void missingFileIsReportedByTheService() throws Exception {
		when(imageService.changeLogo(eq(CLUB_ID), any(), isNull()))
			.thenThrow(new BusinessException(ErrorCode.VALIDATION).withDetail("error.club.image.missing"));

		mockMvc.perform(multipart("/api/v1/clubs/{clubId}/logo", CLUB_ID).with(user("USER")).with(csrf()))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION"))
			.andExpect(jsonPath("$.detail").value("Thiếu tệp ảnh."));
	}

	@Test
	void imagesAreServedWithoutSession() throws Exception {
		when(imageService.logo(CLUB_ID, null)).thenReturn(new StoredFileContent("image/png", IMAGE));
		when(imageService.cover(CLUB_ID, null)).thenReturn(new StoredFileContent("image/jpeg", IMAGE));

		mockMvc.perform(get("/api/v1/public/clubs/{clubId}/logo", CLUB_ID).param("v", "1"))
			.andExpect(status().isOk())
			.andExpect(header().string("Content-Type", "image/png"))
			.andExpect(header().string("Cache-Control", "max-age=2592000, private"))
			.andExpect(content().bytes(IMAGE));
		mockMvc.perform(get("/api/v1/public/clubs/{clubId}/cover", CLUB_ID))
			.andExpect(status().isOk())
			.andExpect(header().string("Content-Type", "image/jpeg"))
			.andExpect(content().bytes(IMAGE));
	}

	@Test
	void signedInViewerIsPassedToTheService() throws Exception {
		when(imageService.logo(eq(CLUB_ID), notNull())).thenReturn(new StoredFileContent("image/png", IMAGE));

		mockMvc.perform(get("/api/v1/public/clubs/{clubId}/logo", CLUB_ID).with(user("USER")))
			.andExpect(status().isOk())
			.andExpect(content().bytes(IMAGE));
	}

	private static RequestPostProcessor user(String accountType) {
		CurrentUser principal = new CurrentUser(UUID.randomUUID(), accountType);
		return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.authorities()));
	}

}
