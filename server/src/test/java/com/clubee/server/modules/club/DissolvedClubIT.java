package com.clubee.server.modules.club;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.clubee.server.TestClubs;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.file.service.InMemoryObjectStoreConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, InMemoryObjectStoreConfig.class, TestClubs.class})
class DissolvedClubIT {

	private static final Set<RequestMethod> READS = Set.of(RequestMethod.GET, RequestMethod.HEAD, RequestMethod.OPTIONS);

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TestClubs clubs;

	@Autowired
	private JsonMapper jsonMapper;

	@Autowired
	@Qualifier("requestMappingHandlerMapping")
	private RequestMappingHandlerMapping mappings;

	private UUID presidentId;

	private UUID clubId;

	@BeforeEach
	void setUp() {
		presidentId = clubs.account("Lê Chủ Nhiệm");
		clubId = clubs.club(presidentId);
		clubs.dissolve(clubId);
	}

	@Test
	void everyWriteOfTheClubIsRefused() throws Exception {
		List<String> accepted = new ArrayList<>();
		int checked = 0;
		for (RequestMappingInfo mapping : mappings.getHandlerMethods().keySet()) {
			for (String pattern : mapping.getPatternValues()) {
				if (!pattern.startsWith("/api/v1/clubs/{clubId}")) {
					continue;
				}
				for (RequestMethod method : mapping.getMethodsCondition().getMethods()) {
					if (READS.contains(method)) {
						continue;
					}
					checked++;
					MockHttpServletResponse response = write(method, pattern, mapping, presidentId);
					if (response.getStatus() != 422 || !"CLUB_DISSOLVED".equals(codeOf(response))) {
						accepted.add(method + " " + pattern + " -> " + response.getStatus());
					}
				}
			}
		}
		assertThat(accepted).isEmpty();
		assertThat(checked).isGreaterThan(100);
	}

	@Test
	void peopleOutsideTheClubStillGetTheMembershipError() throws Exception {
		MockHttpServletResponse response = mockMvc.perform(request(HttpMethod.POST, "/api/v1/clubs/{clubId}/tasks", clubId)
			.contentType(MediaType.APPLICATION_JSON).content("{}").with(user(clubs.account("Người ngoài"))).with(csrf()))
			.andReturn().getResponse();

		assertThat(response.getStatus()).isEqualTo(403);
		assertThat(codeOf(response)).isEqualTo("NOT_A_MEMBER");
	}

	@Test
	void readsKeepOnlyViewActions() throws Exception {
		JsonNode club = read("/api/v1/clubs/" + clubId);
		assertThat(club.path("status").asString()).isEqualTo("DISSOLVED");
		assertThat(actionsIn(club)).isNotEmpty().allMatch(action -> action.startsWith("VIEW_"));
		assertThat(actionsIn(read("/api/v1/clubs/" + clubId + "/funds"))).allMatch(action -> action.startsWith("VIEW_"));
		assertThat(actionsIn(read("/api/v1/clubs/" + clubId + "/roles"))).allMatch(action -> action.startsWith("VIEW_"));
	}

	private MockHttpServletResponse write(RequestMethod method, String pattern, RequestMappingInfo mapping, UUID actorId)
		throws Exception {
		String url = pattern.replace("{clubId}", clubId.toString()).replaceAll("\\{[^}]*\\}", UUID.randomUUID().toString());
		MediaType contentType = mapping.getConsumesCondition().getConsumableMediaTypes().stream()
			.findFirst()
			.orElse(MediaType.APPLICATION_JSON);
		return mockMvc.perform(request(HttpMethod.valueOf(method.name()), url).contentType(contentType).content("{}")
			.with(user(actorId)).with(csrf())).andReturn().getResponse();
	}

	private JsonNode read(String url) throws Exception {
		return jsonMapper.readTree(mockMvc.perform(get(url).with(user(presidentId))).andReturn().getResponse()
			.getContentAsByteArray());
	}

	private String codeOf(MockHttpServletResponse response) {
		byte[] body = response.getContentAsByteArray();
		return body.length == 0 ? "" : jsonMapper.readTree(body).path("code").asString("");
	}

	private static List<String> actionsIn(JsonNode node) {
		List<String> found = new ArrayList<>();
		for (Map.Entry<String, JsonNode> field : node.properties()) {
			if (field.getKey().equals("allowedActions")) {
				field.getValue().forEach(action -> found.add(action.asString()));
			}
			found.addAll(actionsIn(field.getValue()));
		}
		if (node.isArray()) {
			StreamSupport.stream(node.spliterator(), false).forEach(item -> found.addAll(actionsIn(item)));
		}
		return found;
	}

	private static RequestPostProcessor user(UUID accountId) {
		CurrentUser user = new CurrentUser(accountId, "USER");
		return authentication(new UsernamePasswordAuthenticationToken(user, null, user.authorities()));
	}

}
