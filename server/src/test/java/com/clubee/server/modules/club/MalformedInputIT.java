package com.clubee.server.modules.club;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.clubee.server.TestClubs;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.security.CurrentUser;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, TestClubs.class})
class MalformedInputIT {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TestClubs clubs;

	private UUID presidentId;

	private UUID clubId;

	@BeforeEach
	void setUp() {
		presidentId = clubs.account("Lê Chủ Nhiệm");
		clubId = clubs.club(presidentId);
	}

	@Test
	void nulCharactersAreABadRequest() throws Exception {
		assertThat(statusOf(get("/api/v1/clubs").queryParam("q", "a\0b"))).isEqualTo(400);
		assertThat(statusOf(json(post("/api/v1/clubs/{clubId}/assets", clubId), """
			{"name": "Loa\\u0000 kéo", "category": "AUDIO_LIGHTING", "unitValue": null, "location": "Kho", "custodianId": null,
			 "note": "", "quantities": {"good": 1, "damaged": 0, "lost": 0, "disposed": 0}}
			"""))).isEqualTo(400);
	}

	@Test
	void datesBeyondTheCalendarAreABadRequest() throws Exception {
		assertThat(statusOf(json(post("/api/v1/clubs/{clubId}/session-series", clubId), """
			{"scopeType": "CLUB", "departmentId": null, "title": "Sinh hoạt tuần", "description": "",
			 "startAt": "-1000000000-01-01T00:00:00Z", "endAt": "2027-01-15T10:00:00Z", "location": "B2", "capacity": null,
			 "registrationDeadline": null, "recurrence": {"frequency": "WEEKLY", "until": "2027-02-15"}}
			"""))).isEqualTo(400);
	}

	private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
		return request.contentType(MediaType.APPLICATION_JSON).content(body);
	}

	private int statusOf(MockHttpServletRequestBuilder request) throws Exception {
		CurrentUser user = new CurrentUser(presidentId, "USER");
		return mockMvc.perform(request
			.with(authentication(new UsernamePasswordAuthenticationToken(user, null, user.authorities()))).with(csrf()))
			.andReturn().getResponse().getStatus();
	}

}
