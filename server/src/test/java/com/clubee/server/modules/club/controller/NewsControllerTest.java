package com.clubee.server.modules.club.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.notNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import com.clubee.server.modules.club.dto.NewsDetailResponse;
import com.clubee.server.modules.club.dto.NewsRequest;
import com.clubee.server.modules.club.dto.NewsSummaryResponse;
import com.clubee.server.modules.club.dto.PersonRefResponse;
import com.clubee.server.modules.club.dto.UpdateNewsRequest;
import com.clubee.server.modules.club.service.NewsService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(controllers = NewsController.class)
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class,
	SessionAuthenticator.class})
class NewsControllerTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID ACCOUNT_ID = UUID.randomUUID();

	private static final String LIST = "/api/v1/clubs/" + CLUB_ID + "/news";

	private static final String NEWS = LIST + "/n1";

	private static final Instant AT = Instant.parse("2026-03-01T03:00:00Z");

	private static final PersonRefResponse AUTHOR = new PersonRefResponse("a1", "Trần Bình");

	private static final NewsDetailResponse DRAFT = new NewsDetailResponse("n1", "Đêm nhạc", "Đoạn đầu.", null, "DRAFT",
		AUTHOR, null, AT, "Đoạn đầu.", AT, null, null, List.of("EDIT", "PUBLISH"), 4);

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private NewsService newsService;

	@Test
	void readingNeedsClubAccount() throws Exception {
		for (String path : List.of(LIST, NEWS)) {
			mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
			mockMvc.perform(get(path).with(user("ADMIN")))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ADMIN_ACCOUNT"));
		}
		verifyNoInteractions(newsService);
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "/n1/image", "/n1/publication", "/n1/hiding"})
	void writingNeedsCsrf(String path) throws Exception {
		mockMvc.perform(post(LIST + path).with(user("USER")).contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("CSRF"));
		verifyNoInteractions(newsService);
	}

	@Test
	void listPassesFiltersAndReturnsSummaries() throws Exception {
		NewsSummaryResponse row = new NewsSummaryResponse("n1", "Đêm nhạc", "Đoạn đầu.", "/anh", "HIDDEN", AUTHOR, AT,
			AT);
		when(newsService.list(CLUB_ID, ACCOUNT_ID, "đêm", "HIDDEN", 2))
			.thenReturn(new PageResponse<>(List.of(row), 2, 12, 25, 3));

		mockMvc.perform(get(LIST).param("q", "đêm").param("status", "HIDDEN").param("page", "2").with(user("USER")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.totalPages").value(3))
			.andExpect(jsonPath("$.content[0].status").value("HIDDEN"))
			.andExpect(jsonPath("$.content[0].author.fullName").value("Trần Bình"))
			.andExpect(jsonPath("$.content[0].publishedAt").value("2026-03-01T03:00:00Z"))
			.andExpect(jsonPath("$.content[0].body").doesNotExist());

		mockMvc.perform(get(LIST).with(user("USER"))).andExpect(status().isOk());
		verify(newsService).list(CLUB_ID, ACCOUNT_ID, null, null, 0);
	}

	@Test
	void createReturnsTheDraft() throws Exception {
		when(newsService.create(CLUB_ID, ACCOUNT_ID, new NewsRequest("Đêm nhạc", "Đoạn đầu."))).thenReturn(DRAFT);

		mockMvc.perform(send(post(LIST), """
				{"title": " Đêm nhạc ", "body": "Đoạn đầu.\\n"}
				"""))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.id").value("n1"))
			.andExpect(jsonPath("$.publishedAt").isEmpty())
			.andExpect(jsonPath("$.hiddenBy").isEmpty())
			.andExpect(jsonPath("$.allowedActions[1]").value("PUBLISH"))
			.andExpect(jsonPath("$.version").value(4));
	}

	@Test
	void getAndUpdateReachTheirOwnOperation() throws Exception {
		when(newsService.get(CLUB_ID, "n1", ACCOUNT_ID)).thenReturn(DRAFT);
		when(newsService.update(CLUB_ID, "n1", ACCOUNT_ID, new UpdateNewsRequest("Tên mới", "Đoạn mới.", 3L)))
			.thenReturn(DRAFT);

		mockMvc.perform(get(NEWS).with(user("USER")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.body").value("Đoạn đầu."));
		mockMvc.perform(send(patch(NEWS), """
				{"title": "Tên mới", "body": "Đoạn mới.", "version": 3}
				"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.version").value(4));
	}

	@Test
	void imagePublicationAndHidingReachTheirOwnOperation() throws Exception {
		MockMultipartFile file = new MockMultipartFile("file", "tin.png", "image/png", new byte[1]);
		when(newsService.changeImage(eq(CLUB_ID), eq("n1"), eq(ACCOUNT_ID), notNull())).thenReturn(DRAFT);
		when(newsService.publish(CLUB_ID, "n1", ACCOUNT_ID, 4L)).thenReturn(DRAFT);
		when(newsService.hide(CLUB_ID, "n1", ACCOUNT_ID, 5L)).thenReturn(DRAFT);

		mockMvc.perform(multipart(NEWS + "/image").file(file).with(user("USER")).with(csrf()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value("n1"));
		mockMvc.perform(send(post(NEWS + "/publication"), "{\"version\": 4}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value("n1"));
		mockMvc.perform(send(post(NEWS + "/hiding"), "{\"version\": 5}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value("n1"));
	}

	@Test
	void errorsKeepTheirCodeAndMessage() throws Exception {
		when(newsService.get(any(), any(), any())).thenThrow(new BusinessException(ErrorCode.NEWS_NOT_FOUND));
		when(newsService.publish(any(), any(), any(), any()))
			.thenThrow(new BusinessException(ErrorCode.NEWS_ALREADY_PUBLISHED));
		when(newsService.hide(any(), any(), any(), any()))
			.thenThrow(new BusinessException(ErrorCode.NEWS_NOT_PUBLISHED));
		when(newsService.create(any(), any(), any())).thenThrow(new BusinessException(ErrorCode.VALIDATION)
			.withFieldError("title", "validation.news.title.size"));

		mockMvc.perform(get(NEWS).with(user("USER")))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("NEWS_NOT_FOUND"))
			.andExpect(jsonPath("$.detail").value("Không tìm thấy tin."));
		mockMvc.perform(send(post(NEWS + "/publication"), "{}"))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("NEWS_ALREADY_PUBLISHED"))
			.andExpect(jsonPath("$.detail").value("Tin đã được xuất bản."));
		mockMvc.perform(send(post(NEWS + "/hiding"), "{}"))
			.andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.code").value("NEWS_NOT_PUBLISHED"))
			.andExpect(jsonPath("$.detail").value("Chỉ ẩn được tin đang xuất bản."));
		mockMvc.perform(send(post(LIST), "{}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("title"))
			.andExpect(jsonPath("$.errors[0].message").value("Tiêu đề cần từ 5 đến 150 ký tự."));
	}

	private static MockHttpServletRequestBuilder send(MockHttpServletRequestBuilder request, String body) {
		return request.with(user("USER")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body);
	}

	private static RequestPostProcessor user(String accountType) {
		CurrentUser principal = new CurrentUser(ACCOUNT_ID, accountType);
		return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.authorities()));
	}

}
