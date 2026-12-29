package com.clubee.server.modules.club;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.clubee.server.TestClubs;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.file.service.InMemoryObjectStoreConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, InMemoryObjectStoreConfig.class, TestClubs.class})
class AccessControlIT {

	private static final String CLUB_PATH = "/api/v1/clubs/{clubId}";

	private static final String BODY = """
		{"appointments": [], "version": 0}
		""";

	private static final List<String> PUBLIC_PATHS = List.of("/api/v1/public/", "/api/v1/auth/", "/api/v1/school/");

	private static final List<String> SHAPE_CHECKED_FIRST = Stream.of("POST /handovers", "POST /join-requests",
			"POST /my-membership/transitions", "POST /permission-groups", "PATCH /permission-groups/{groupId}",
			"POST /positions", "POST /positions/{positionId}/revocation", "POST /presidency-transfer-requests",
			"POST /roles", "PATCH /roles/{roleId}", "POST /terms/{termId}/extensions")
		.map(endpoint -> endpoint.replace(" /", " " + CLUB_PATH + "/") + " -> 400 VALIDATION")
		.toList();

	private static final Set<String> CHANGES_ON_READ = Set.of("fund", "spring_session", "spring_session_attributes");

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TestClubs clubs;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private JsonMapper jsonMapper;

	@Autowired
	@Qualifier("requestMappingHandlerMapping")
	private RequestMappingHandlerMapping mappings;

	private UUID clubId;

	@BeforeEach
	void setUp() {
		clubId = clubs.club(clubs.account("Lê Chủ Nhiệm"));
	}

	@Test
	void visitorsReachOnlyThePublicEndpoints() throws Exception {
		assertThat(violations(anonymous(), path -> PUBLIC_PATHS.stream().noneMatch(path::startsWith),
			(status, code) -> status == 401)).isEmpty();
	}

	@Test
	void peopleOfAnotherClubReachNothingInside() throws Exception {
		UUID outsiderId = clubs.account("Người Ngoài");
		clubs.club(outsiderId);

		assertThat(violations(user(outsiderId), path -> path.startsWith(CLUB_PATH),
			(status, code) -> status == 403 || status == 404 || status == 422 && code.equals("INVALID_CODE")))
			.containsExactlyInAnyOrderElementsOf(SHAPE_CHECKED_FIRST);
	}

	@Test
	void anOrdinaryMemberCannotWriteWithoutARight() throws Exception {
		UUID memberId = clubs.member(clubId, "Thành Viên Thường");

		assertThat(violations(user(memberId), path -> path.startsWith(CLUB_PATH),
			(status, code) -> status < 500)).isEmpty();
	}

	private List<String> violations(RequestPostProcessor caller, java.util.function.Predicate<String> included,
		BiPredicate<Integer, String> refused) throws Exception {
		Map<String, Long> before = rowCounts();
		List<String> violations = new ArrayList<>();
		int checked = 0;
		for (RequestMappingInfo mapping : mappings.getHandlerMethods().keySet()) {
			for (String pattern : mapping.getPatternValues()) {
				if (!pattern.startsWith("/api/v1/") || !included.test(pattern)) {
					continue;
				}
				for (RequestMethod method : mapping.getMethodsCondition().getMethods()) {
					checked++;
					MockHttpServletResponse response = call(method, pattern, mapping, caller);
					if (!refused.test(response.getStatus(), codeOf(response))) {
						violations.add(method + " " + pattern + " -> " + response.getStatus() + " " + codeOf(response));
					}
				}
			}
		}
		assertThat(checked).isGreaterThan(200);
		assertThat(rowCounts()).isEqualTo(before);
		return violations;
	}

	private MockHttpServletResponse call(RequestMethod method, String pattern, RequestMappingInfo mapping,
		RequestPostProcessor caller) throws Exception {
		String url = pattern.replace("{clubId}", clubId.toString()).replace("{versionNumber}", "1")
			.replaceAll("\\{[^}]*\\}", UUID.randomUUID().toString());
		MediaType contentType = mapping.getConsumesCondition().getConsumableMediaTypes().stream()
			.findFirst()
			.orElse(MediaType.APPLICATION_JSON);
		return mockMvc.perform(request(HttpMethod.valueOf(method.name()), url).contentType(contentType)
			.queryParam("role", "PRESIDENT").queryParam("scopeId", clubId.toString()).content(BODY)
			.with(caller).with(csrf())).andReturn().getResponse();
	}

	private Map<String, Long> rowCounts() {
		Map<String, Long> counts = new TreeMap<>();
		jdbc.queryForList("""
			SELECT table_name FROM information_schema.tables
			WHERE table_schema = 'public' AND table_type = 'BASE TABLE'
			""", String.class).stream()
			.filter(table -> !CHANGES_ON_READ.contains(table.toLowerCase()))
			.forEach(table -> counts.put(table, jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class)));
		return counts;
	}

	private String codeOf(MockHttpServletResponse response) {
		byte[] body = response.getContentAsByteArray();
		String type = response.getContentType();
		return body.length == 0 || type == null || !type.contains("json") ? ""
			: jsonMapper.readTree(body).path("code").asString("");
	}

	private static RequestPostProcessor user(UUID accountId) {
		CurrentUser user = new CurrentUser(accountId, "USER");
		return authentication(new UsernamePasswordAuthenticationToken(user, null, user.authorities()));
	}

}
