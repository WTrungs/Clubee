package com.clubee.server.modules.club.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.clubee.server.common.config.SecurityConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.ProblemFactory;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.common.security.ProblemAccessDeniedHandler;
import com.clubee.server.common.security.ProblemAuthenticationEntryPoint;
import com.clubee.server.common.security.ProblemResponseWriter;
import com.clubee.server.common.security.SessionAuthenticator;
import com.clubee.server.modules.club.dto.PublicNewsDetailResponse;
import com.clubee.server.modules.club.dto.PublicNewsSummaryResponse;
import com.clubee.server.modules.club.service.PublicNewsService;
import com.clubee.server.modules.file.api.StoredFileContent;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = PublicNewsController.class)
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class,
	SessionAuthenticator.class})
class PublicNewsControllerTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final String LIST = "/api/v1/public/clubs/" + CLUB_ID + "/news";

	private static final Instant AT = Instant.parse("2026-03-01T03:00:00Z");

	private static final byte[] IMAGE = {1, 2, 3};

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private PublicNewsService newsService;

	@Test
	void newsIsReadWithoutSessionAndWithoutAuthor() throws Exception {
		when(newsService.list(CLUB_ID, 1)).thenReturn(new PageResponse<>(
			List.of(new PublicNewsSummaryResponse("n1", "Đêm nhạc", "Đoạn đầu.", null, AT)), 1, 12, 13, 2));
		when(newsService.get(CLUB_ID, "n1")).thenReturn(new PublicNewsDetailResponse("n1", "Đêm nhạc", "Đoạn đầu.",
			null, AT, "Đoạn đầu.", CLUB_ID.toString(), "CLB Âm nhạc"));

		mockMvc.perform(get(LIST).param("page", "1"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.totalElements").value(13))
			.andExpect(jsonPath("$.content[0].title").value("Đêm nhạc"))
			.andExpect(jsonPath("$.content[0].imageUrl").isEmpty())
			.andExpect(jsonPath("$.content[0].author").doesNotExist());
		mockMvc.perform(get(LIST + "/n1"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.body").value("Đoạn đầu."))
			.andExpect(jsonPath("$.clubName").value("CLB Âm nhạc"))
			.andExpect(jsonPath("$.publishedAt").value("2026-03-01T03:00:00Z"))
			.andExpect(jsonPath("$.author").doesNotExist());
	}

	@Test
	void missingClubAndNewsAreNotFound() throws Exception {
		when(newsService.list(any(), anyInt())).thenThrow(new BusinessException(ErrorCode.CLUB_NOT_FOUND));
		when(newsService.get(any(), any())).thenThrow(new BusinessException(ErrorCode.NEWS_NOT_FOUND));

		mockMvc.perform(get(LIST))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("CLUB_NOT_FOUND"));
		mockMvc.perform(get(LIST + "/n1"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("NEWS_NOT_FOUND"));
	}

	@Test
	void imageIsServedToGuestsAndSignedInViewers() throws Exception {
		CurrentUser viewer = new CurrentUser(UUID.randomUUID(), "USER");
		when(newsService.image(CLUB_ID, "n1", null)).thenReturn(new StoredFileContent("image/png", IMAGE));
		when(newsService.image(CLUB_ID, "n1", viewer.id())).thenReturn(new StoredFileContent("image/jpeg", IMAGE));

		mockMvc.perform(get(LIST + "/n1/image").param("v", "1"))
			.andExpect(status().isOk())
			.andExpect(header().string("Content-Type", "image/png"))
			.andExpect(header().string("Cache-Control", "max-age=2592000, private"))
			.andExpect(content().bytes(IMAGE));
		mockMvc.perform(get(LIST + "/n1/image")
				.with(authentication(new UsernamePasswordAuthenticationToken(viewer, null, viewer.authorities()))))
			.andExpect(status().isOk())
			.andExpect(header().string("Content-Type", "image/jpeg"));
	}

}
