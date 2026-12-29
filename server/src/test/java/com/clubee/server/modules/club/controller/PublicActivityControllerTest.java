package com.clubee.server.modules.club.controller;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import com.clubee.server.modules.club.dto.OpenActivityResponse;
import com.clubee.server.modules.club.dto.PublicActivityResponse;
import com.clubee.server.modules.club.service.OpenActivityService;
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

@WebMvcTest(controllers = PublicActivityController.class)
@Import({
	SecurityConfig.class,
	ProblemFactory.class,
	ProblemResponseWriter.class,
	ProblemAuthenticationEntryPoint.class,
	ProblemAccessDeniedHandler.class,
	SessionAuthenticator.class})
class PublicActivityControllerTest {

	private static final Instant AT = Instant.parse("2026-03-01T03:00:00Z");

	private static final UUID CLUB_ID = UUID.randomUUID();

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private OpenActivityService activityService;

	@Test
	void eachTypeOnlyCarriesItsOwnFields() throws Exception {
		when(activityService.ofAllClubs(new OpenActivityService.Search(null, null, null, 0, 12)))
			.thenReturn(new PageResponse<>(List.of(
				new OpenActivityResponse.Event("EVENT", "e1", "c1", "CLB Âm nhạc", "Nghệ thuật", "Đêm nhạc", AT, AT,
					"OFFLINE", null, null, null),
				new OpenActivityResponse.Recruitment("RECRUITMENT", "r1", "c1", "CLB Âm nhạc", "Nghệ thuật", "Đợt 1",
					AT, List.of("Ban Chuyên môn"))), 0, 12, 2, 1));

		mockMvc.perform(get("/api/v1/public/activities"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content[0].type").value("EVENT"))
			.andExpect(jsonPath("$.content[0].clubField").value("Nghệ thuật"))
			.andExpect(jsonPath("$.content[0].startAt").value("2026-03-01T03:00:00Z"))
			.andExpect(jsonPath("$.content[0].location").value(nullValue()))
			.andExpect(jsonPath("$.content[0].seatsLeft").value(nullValue()))
			.andExpect(jsonPath("$.content[0].registrationDeadline").value(nullValue()))
			.andExpect(jsonPath("$.content[0].closesAt").doesNotHaveJsonPath())
			.andExpect(jsonPath("$.content[0].departments").doesNotHaveJsonPath())
			.andExpect(jsonPath("$.content[1].type").value("RECRUITMENT"))
			.andExpect(jsonPath("$.content[1].closesAt").value("2026-03-01T03:00:00Z"))
			.andExpect(jsonPath("$.content[1].departments[0]").value("Ban Chuyên môn"))
			.andExpect(jsonPath("$.content[1].startAt").doesNotHaveJsonPath())
			.andExpect(jsonPath("$.content[1].seatsLeft").doesNotHaveJsonPath());
	}

	@Test
	void filtersReachTheService() throws Exception {
		CurrentUser user = new CurrentUser(UUID.randomUUID(), "USER");
		OpenActivityService.Search search = new OpenActivityService.Search("EVENT", "Nghệ thuật", "đêm", 1, 24);
		when(activityService.ofAllClubs(search)).thenReturn(new PageResponse<>(List.of(), 1, 24, 30, 2));
		when(activityService.ofClubsWithout(user.id(), search)).thenReturn(new PageResponse<>(List.of(), 1, 24, 25, 2));

		mockMvc.perform(get("/api/v1/public/activities").param("type", "EVENT").param("field", "Nghệ thuật")
				.param("q", "đêm").param("page", "1").param("size", "24"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.totalElements").value(30));
		mockMvc.perform(get("/api/v1/me/open-activities").param("type", "EVENT").param("field", "Nghệ thuật")
				.param("q", "đêm").param("page", "1").param("size", "24")
				.with(authentication(new UsernamePasswordAuthenticationToken(user, null, user.authorities()))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.totalElements").value(25));
	}

	@Test
	void myListNeedsSession() throws Exception {
		mockMvc.perform(get("/api/v1/me/open-activities"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
	}

	@Test
	void pastActivitiesAreReadWithoutSession() throws Exception {
		UUID closed = UUID.randomUUID();
		when(activityService.past(CLUB_ID, 1)).thenReturn(new PageResponse<>(
			List.of(new PublicActivityResponse("e1", "Đêm nhạc", AT, AT, "OFFLINE", "Hội trường", "Đoạn đầu.")), 1, 6,
			7, 2));
		when(activityService.past(closed, 0)).thenThrow(new BusinessException(ErrorCode.CLUB_NOT_FOUND));

		mockMvc.perform(get("/api/v1/public/clubs/{clubId}/activities", CLUB_ID).param("page", "1"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.size").value(6))
			.andExpect(jsonPath("$.content[0].excerpt").value("Đoạn đầu."));
		mockMvc.perform(get("/api/v1/public/clubs/{clubId}/activities", closed))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("CLUB_NOT_FOUND"));
	}

}
