package com.clubee.server.modules.club;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.StudentFixtures;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.file.service.InMemoryObjectStoreConfig;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.repository.MembershipRepository;
import com.clubee.server.modules.org.TestPositionFixtures;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.term.api.TermApi;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfig.class, InMemoryObjectStoreConfig.class})
class ClubFlowIT {

	@LocalServerPort
	private int port;

	@Autowired
	private AccountRepository accountRepository;

	@Autowired
	private MembershipRepository membershipRepository;

	@Autowired
	private PositionAssignmentRepository positionRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private ClubRoleRepository roleRepository;

	@Autowired
	private TermApi termApi;

	@Autowired
	private JsonMapper jsonMapper;

	@Test
	void createManageAndDissolveClub() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		String name = "CLB Đàn Tranh " + marker;
		Session founder = signUp("founder-" + marker + "@example.com");
		Session outsider = signUp("outsider-" + marker + "@example.com");

		HttpResponse<String> created = founder.send("POST", "/clubs", """
			{"name": "%s", "shortName": "DT", "field": "Nghệ thuật %s", "description": "Học đàn tranh hằng tuần."}
			""".formatted(name, marker));
		assertThat(created.statusCode()).isEqualTo(201);
		JsonNode club = json(created);
		String clubId = club.path("id").asString();
		assertThat(club.path("memberCount").asInt()).isEqualTo(1);
		assertThat(club.path("currentTerm").path("status").asString()).isEqualTo("RUNNING");
		assertThat(club.path("myPositionTitles").get(0).asString()).isEqualTo("Chủ nhiệm");
		assertThat(club.path("lastStatusChange").isNull()).isTrue();

		JsonNode membership = json(founder.send("GET", "/me", null)).path("memberships").get(0);
		assertThat(membership.path("clubId").asString()).isEqualTo(clubId);
		assertThat(membership.path("memberStatus").asString()).isEqualTo("ACTIVE");
		assertThat(membership.path("clubStatus").asString()).isEqualTo("ACTIVE");

		String keyword = "?q=" + URLEncoder.encode("dan tranh " + marker, StandardCharsets.UTF_8);
		JsonNode directory = json(outsider.send("GET", "/clubs" + keyword, null));
		assertThat(directory.path("totalElements").asInt()).isEqualTo(1);
		assertThat(directory.path("content").get(0).path("allowedActions").get(0).asString())
			.isEqualTo("REQUEST_TO_JOIN");
		assertThat(json(anonymous("/public/clubs" + keyword)).path("totalElements").asInt()).isEqualTo(1);
		assertThat(anonymous("/public/clubs/" + clubId).statusCode()).isEqualTo(200);
		assertThat(anonymous("/public/club-fields").body()).contains(marker);

		for (String path : List.of("/clubs/" + clubId, "/clubs/" + clubId + "/settings")) {
			HttpResponse<String> denied = outsider.send("GET", path, null);
			assertThat(denied.statusCode()).isEqualTo(403);
			assertThat(json(denied).path("code").asString()).isEqualTo("NOT_A_MEMBER");
		}

		String profile = """
			{"name": "%s", "shortName": "DT", "field": "Nghệ thuật", "description": "Học đàn tranh hằng tuần.",
			 "contactEmail": "dt@example.com", "contactPhone": null, "contactUrl": null, "rules": "Đi đúng giờ.",
			 "collectsStudentId": true, "version": %d}
			""";
		long version = club.path("version").asLong();
		JsonNode updated = json(founder.send("PATCH", "/clubs/" + clubId, profile.formatted(name, version)));
		assertThat(updated.path("rules").asString()).isEqualTo("Đi đúng giờ.");
		assertThat(updated.path("version").asLong()).isEqualTo(version + 1);
		assertThat(founder.send("PATCH", "/clubs/" + clubId, profile.formatted(name, version)).statusCode())
			.isEqualTo(409);

		JsonNode settings = json(founder.send("GET", "/clubs/" + clubId + "/settings", null));
		HttpResponse<String> invalid = founder.send("PATCH", "/clubs/" + clubId + "/settings",
			settingsBody(0, settings.path("version").asLong()));
		assertThat(invalid.statusCode()).isEqualTo(400);
		assertThat(json(invalid).path("errors").get(0).path("field").asString()).isEqualTo("inviteLinkDays");
		assertThat(json(invalid).path("errors").get(0).path("message").asString())
			.isEqualTo("Hạn liên kết mời từ 1 đến 30 ngày.");
		JsonNode saved = json(founder.send("PATCH", "/clubs/" + clubId + "/settings",
			settingsBody(10, settings.path("version").asLong())));
		assertThat(saved.path("inviteLinkDays").asInt()).isEqualTo(10);
		assertThat(saved.path("version").asLong()).isEqualTo(settings.path("version").asLong() + 1);
		assertThat(saved.path("updatedBy").path("fullName").asString()).isEqualTo("Nguyễn An");

		JsonNode suspended = transition(founder, clubId, "SUSPEND", version + 1);
		assertThat(suspended.path("status").asString()).isEqualTo("SUSPENDED");
		assertThat(suspended.path("lastStatusChange").path("at").asString()).isNotBlank();
		assertThat(anonymous("/public/clubs/" + clubId).statusCode()).isEqualTo(404);
		JsonNode reactivated = transition(founder, clubId, "REACTIVATE", suspended.path("version").asLong());
		JsonNode dissolved = transition(founder, clubId, "DISSOLVE", reactivated.path("version").asLong());
		assertThat(dissolved.path("status").asString()).isEqualTo("DISSOLVED");
		assertThat(dissolved.path("lastStatusChange").path("status").asString()).isEqualTo("DISSOLVED");

		HttpResponse<String> afterDissolve = founder.send("PATCH", "/clubs/" + clubId,
			profile.formatted(name, dissolved.path("version").asLong()));
		assertThat(afterDissolve.statusCode()).isEqualTo(422);
		assertThat(json(afterDissolve).path("code").asString()).isEqualTo("CLUB_DISSOLVED");
		assertThat(json(anonymous("/public/clubs" + keyword)).path("totalElements").asInt()).isZero();
		assertThat(json(outsider.send("GET", "/clubs" + keyword, null)).path("totalElements").asInt()).isZero();
		assertThat(json(founder.send("GET", "/clubs" + keyword, null)).path("totalElements").asInt()).isEqualTo(1);
	}

	@Test
	void listsClubsInVietnameseNameOrder() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session founder = signUp("sorter-" + marker + "@example.com");
		for (String prefix : List.of("CLB Võ thuật", "CLB Đàn tranh", "CLB bóng đá", "CLB Âm nhạc")) {
			assertThat(founder.send("POST", "/clubs", """
				{"name": "%s %s", "shortName": "SX", "field": "Khác", "description": "Dùng để kiểm tra thứ tự."}
				""".formatted(prefix, marker)).statusCode()).isEqualTo(201);
		}
		List<String> expected = Stream.of("CLB Âm nhạc", "CLB bóng đá", "CLB Đàn tranh", "CLB Võ thuật")
			.map(prefix -> prefix + " " + marker)
			.toList();

		assertThat(names(json(founder.send("GET", "/clubs?q=" + marker, null)).path("content"), "name"))
			.containsExactlyElementsOf(expected);
		assertThat(names(json(anonymous("/public/clubs?q=" + marker)).path("content"), "name"))
			.containsExactlyElementsOf(expected);
		assertThat(names(json(founder.send("GET", "/me", null)).path("memberships"), "clubName"))
			.containsExactlyElementsOf(expected);
	}

	@Test
	void changesLogoAndServesItByClubStatus() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session founder = signUp("logo-" + marker + "@example.com");
		Session outsider = signUp("logo-outsider-" + marker + "@example.com");
		JsonNode club = createClub(founder, "CLB Nhiếp ảnh " + marker);
		String clubId = club.path("id").asString();
		assertThat(club.path("logoUrl").isNull()).isTrue();
		assertThat(anonymous("/public/clubs/" + clubId + "/logo").statusCode()).isEqualTo(404);
		byte[] logo = png(40);
		byte[] cover = png(60);

		assertThat(outsider.upload("/clubs/" + clubId + "/logo", "logo.png", logo).statusCode()).isEqualTo(403);
		HttpResponse<String> notAnImage = founder.upload("/clubs/" + clubId + "/logo", "logo.pdf", logo);
		assertThat(json(notAnImage).path("detail").asString()).isEqualTo("Logo CLB chỉ nhận tệp JPG hoặc PNG.");
		JsonNode withLogo = json(founder.upload("/clubs/" + clubId + "/logo", "logo.png", logo));
		JsonNode withCover = json(founder.upload("/clubs/" + clubId + "/cover", "bia.png", cover));

		long version = club.path("version").asLong();
		assertThat(withLogo.path("version").asLong()).isEqualTo(version + 1);
		assertThat(withCover.path("version").asLong()).isEqualTo(version + 2);
		String logoUrl = withCover.path("logoUrl").asString();
		String coverUrl = withCover.path("coverUrl").asString();
		HttpResponse<byte[]> shown = new Session().download(logoUrl);
		assertThat(shown.statusCode()).isEqualTo(200);
		assertThat(shown.headers().firstValue("Content-Type")).hasValue("image/png");
		assertThat(shown.body()).isEqualTo(logo);
		assertThat(new Session().download(coverUrl).body()).isEqualTo(cover);
		assertThat(json(anonymous("/public/clubs/" + clubId)).path("logoUrl").asString()).isEqualTo(logoUrl);
		assertThat(json(anonymous("/public/clubs?q=" + marker)).path("content").get(0).path("coverUrl").asString())
			.isEqualTo(coverUrl);

		transition(founder, clubId, "SUSPEND", withCover.path("version").asLong());
		assertThat(new Session().download(logoUrl).statusCode()).isEqualTo(404);
		assertThat(outsider.download(logoUrl).statusCode()).isEqualTo(404);
		assertThat(founder.download(logoUrl).body()).isEqualTo(logo);
		JsonNode seenByOutsider = json(outsider.send("GET", "/clubs?q=" + marker, null)).path("content").get(0);
		assertThat(seenByOutsider.path("logoUrl").isNull()).isTrue();
		assertThat(json(founder.send("GET", "/me", null)).path("memberships").get(0).path("logoUrl").asString())
			.isEqualTo(logoUrl);
	}

	@Test
	void logoAndCoverUploadedTogetherAreBothKept() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session founder = signUp("together-" + marker + "@example.com");
		String path = "/clubs/" + createClub(founder, "CLB Thiết kế " + marker).path("id").asString();
		byte[] image = png(40);

		try (ExecutorService uploads = Executors.newFixedThreadPool(2)) {
			for (int round = 0; round < 5; round++) {
				List<Future<HttpResponse<String>>> responses = uploads.invokeAll(List.of(
					() -> founder.upload(path + "/logo", "logo.png", image),
					() -> founder.upload(path + "/cover", "bia.png", image)));
				for (Future<HttpResponse<String>> response : responses) {
					assertThat(response.get().statusCode()).isEqualTo(200);
				}
			}
		}
	}

	@Test
	void newsIsPublicOnlyWhilePublished() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session founder = signUp("news-" + marker + "@example.com");
		Session outsider = signUp("news-outsider-" + marker + "@example.com");
		JsonNode club = createClub(founder, "CLB Truyền thông " + marker);
		String clubId = club.path("id").asString();
		String news = "/clubs/" + clubId + "/news";
		assertThat(club.path("allowedActions").toString()).contains("MANAGE_NEWS");
		assertThat(json(outsider.send("GET", news, null)).path("code").asString()).isEqualTo("NOT_A_MEMBER");
		assertThat(json(founder.send("GET", "/clubs/" + UUID.randomUUID() + "/news", null)).path("code").asString())
			.isEqualTo("NOT_A_MEMBER");
		JsonNode invalid = json(founder.send("POST", news, """
			{"title": "Tin", "body": "Ngắn quá"}
			"""));
		assertThat(names(invalid.path("errors"), "field")).containsExactlyInAnyOrder("title", "body");
		assertThat(names(invalid.path("errors"), "message")).contains("Nội dung cần từ 20 đến 10.000 ký tự.");

		JsonNode draft = writeNews(founder, news, "Đêm nhạc gây quỹ");
		String id = draft.path("id").asString();
		assertThat(draft.path("status").asString()).isEqualTo("DRAFT");
		assertThat(draft.path("body").asString()).isEqualTo("Dòng <b>đầu</b> của tin.\n\nDòng hai của tin.");
		assertThat(draft.path("excerpt").asString()).isEqualTo("Dòng <b>đầu</b> của tin. Dòng hai của tin.");
		byte[] image = png(30);
		JsonNode withImage = json(founder.upload(news + "/" + id + "/image", "tin.png", image));
		String imageUrl = withImage.path("imageUrl").asString();
		assertNewsClosedToGuests(clubId, id, imageUrl);
		assertThat(outsider.download(imageUrl).statusCode()).isEqualTo(404);
		assertThat(founder.download(imageUrl).body()).isEqualTo(image);

		JsonNode published = changeNews(founder, news + "/" + id + "/publication", withImage, 200);
		assertThat(changeNews(founder, news + "/" + id + "/publication", withImage, 409).path("code").asString())
			.isEqualTo("VERSION_CONFLICT");
		assertThat(changeNews(founder, news + "/" + id + "/publication", published, 422).path("code").asString())
			.isEqualTo("NEWS_ALREADY_PUBLISHED");
		JsonNode shown = json(anonymous("/public" + news + "/" + id));
		assertThat(shown.path("body").asString()).isEqualTo(draft.path("body").asString());
		assertThat(shown.has("author")).isFalse();
		assertThat(new Session().download(imageUrl).body()).isEqualTo(image);

		JsonNode second = writeNews(founder, news, "Giải cờ vua mùa xuân");
		String secondId = second.path("id").asString();
		assertThat(names(json(founder.send("GET", news, null)).path("content"), "id")).containsExactly(secondId, id);
		changeNews(founder, news + "/" + secondId + "/publication", second, 200);
		assertThat(names(json(anonymous("/public" + news)).path("content"), "id")).containsExactly(secondId, id);
		assertThat(names(json(anonymous("/public/clubs/" + clubId)).path("news"), "id")).containsExactly(secondId, id);

		JsonNode hidden = changeNews(founder, news + "/" + id + "/hiding", published, 200);
		assertThat(hidden.path("hiddenBy").path("fullName").asString()).isEqualTo("Nguyễn An");
		assertNewsClosedToGuests(clubId, id, imageUrl);
		assertThat(names(json(founder.send("GET", news + "?status=HIDDEN&q=dem+nhac", null)).path("content"), "id"))
			.containsExactly(id);
		assertThat(json(founder.send("GET", news + "?status=HIDDEN&q=co+vua", null)).path("totalElements").asInt())
			.isZero();

		changeNews(founder, news + "/" + id + "/publication", hidden, 200);
		assertThat(json(anonymous("/public" + news + "/" + id)).path("publishedAt").asString())
			.isEqualTo(shown.path("publishedAt").asString());
		assertThat(names(json(anonymous("/public" + news)).path("content"), "id")).containsExactly(secondId, id);
	}

	@Test
	void draftsTakeTheirPlaceAmongPublishedNewsByLastEdit() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session founder = signUp("news-order-" + marker + "@example.com");
		String news = "/clubs/" + createClub(founder, "CLB Báo chí " + marker).path("id").asString() + "/news";
		JsonNode draft = writeNews(founder, news, "Bản nháp viết trước");
		JsonNode published = writeNews(founder, news, "Tin xuất bản sau");
		String draftId = draft.path("id").asString();
		String publishedId = published.path("id").asString();
		changeNews(founder, news + "/" + publishedId + "/publication", published, 200);
		assertThat(names(json(founder.send("GET", news, null)).path("content"), "id"))
			.containsExactly(publishedId, draftId);

		assertThat(founder.send("PATCH", news + "/" + draftId, """
			{"title": "Bản nháp vừa sửa", "body": "Nội dung đủ dài sau khi sửa.", "version": %d}
			""".formatted(draft.path("version").asLong())).statusCode()).isEqualTo(200);
		assertThat(names(json(founder.send("GET", news, null)).path("content"), "id"))
			.containsExactly(draftId, publishedId);
	}

	@Test
	void openActivitiesFollowRegistrationSeatsAndMembership() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		String outsiderEmail = "act-outsider-" + marker + "@example.com";
		Session founder = signUp("act-" + marker + "@example.com");
		Session outsider = signUp(outsiderEmail);
		String clubId = createClub(founder, "CLB Kịch nói " + marker).path("id").asString();
		Instant startAt = Instant.now().plus(Duration.ofDays(5)).truncatedTo(ChronoUnit.SECONDS);
		JsonNode event = createEvent(founder, clubId, "Đêm kịch " + marker, startAt);
		String eventId = event.path("id").asString();
		String search = "/open-activities?q=dem+kich+" + marker;
		String publicSearch = "/public/activities?q=dem+kich+" + marker;
		assertThat(json(anonymous(publicSearch)).path("totalElements").asInt()).isZero();

		openRegistration(founder, clubId, event);

		JsonNode open = json(anonymous(publicSearch)).path("content").get(0);
		assertThat(open.path("type").asString()).isEqualTo("EVENT");
		assertThat(open.path("id").asString()).isEqualTo(eventId);
		assertThat(open.path("clubName").asString()).isEqualTo("CLB Kịch nói " + marker);
		assertThat(Instant.parse(open.path("startAt").asString())).isEqualTo(startAt);
		assertThat(open.path("seatsLeft").asInt()).isEqualTo(2);
		assertThat(open.has("closesAt")).isFalse();
		assertThat(json(anonymous(publicSearch + "&type=RECRUITMENT")).path("totalElements").asInt()).isZero();
		assertThat(json(anonymous(publicSearch + "&field=Kh%C3%A1c")).path("totalElements").asInt()).isEqualTo(1);
		assertThat(json(anonymous(publicSearch + "&field=Kh")).path("totalElements").asInt()).isZero();

		Session guest = new Session();
		guest.send("GET", "/me", null);
		assertThat(guest.send("POST", "/public/events/" + eventId + "/guest-registrations", """
			{"fullName": "Lê Khách Mời", "email": "guest-%s@example.com", "phone": null}
			""".formatted(marker)).statusCode()).isEqualTo(201);
		JsonNode profile = json(anonymous("/public/clubs/" + clubId));
		assertThat(names(profile.path("guestEvents"), "id")).containsExactly(eventId);
		assertThat(profile.path("guestEvents").get(0).path("seatsLeft").asInt()).isEqualTo(1);
		assertThat(profile.path("ongoingActivities").isArray()).isTrue();
		assertThat(profile.path("ongoingActivities").size()).isZero();
		assertThat(profile.path("openRecruitments").size()).isZero();

		assertThat(names(json(outsider.send("GET", "/me" + search, null)).path("content"), "id"))
			.containsExactly(eventId);
		assertThat(json(founder.send("GET", "/me" + search, null)).path("totalElements").asInt()).isZero();
		addMember(clubId, outsiderEmail);
		jdbcTemplate.update("""
			UPDATE membership SET status = 'PENDING', joined_on = NULL WHERE club_id = ? AND account_id = ?
			""", UUID.fromString(clubId), accountId(outsiderEmail));
		assertThat(json(outsider.send("GET", "/me" + search, null)).path("totalElements").asInt()).isZero();
	}

	@Test
	void publicPageMovesActivitiesFromOngoingToPast() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session founder = signUp("past-" + marker + "@example.com");
		JsonNode club = createClub(founder, "CLB Tranh biện " + marker);
		String clubId = club.path("id").asString();
		Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
		JsonNode created = createEvent(founder, clubId, "Tranh biện mở", now.plus(Duration.ofDays(2)));
		String event = created.path("id").asString();
		String past = "/public/clubs/" + clubId + "/activities";
		assertThat(json(anonymous(past)).path("totalElements").asInt()).isZero();

		moveEvent(event, now.minusSeconds(3600), now.plusSeconds(3600));
		JsonNode ongoing = json(anonymous("/public/clubs/" + clubId)).path("ongoingActivities").get(0);
		assertThat(ongoing.path("id").asString()).isEqualTo(event);
		assertThat(ongoing.path("location").asString()).isEqualTo("Hội trường lớn");
		assertThat(ongoing.path("excerpt").asString()).isEqualTo("Mô tả hoạt động mở cho khách.");
		assertThat(json(anonymous(past)).path("totalElements").asInt()).isZero();

		moveEvent(event, now.minusSeconds(7200), now.minusSeconds(3600));
		assertThat(json(anonymous("/public/clubs/" + clubId)).path("ongoingActivities").size()).isZero();
		JsonNode page = json(anonymous(past));
		assertThat(names(page.path("content"), "id")).containsExactly(event);
		assertThat(page.path("size").asInt()).isEqualTo(6);

		transition(founder, clubId, "SUSPEND", club.path("version").asLong());
		assertThat(json(anonymous(past)).path("code").asString()).isEqualTo("CLUB_NOT_FOUND");
	}

	@Test
	void dissolvingWaitsForEventsThenIsLoggedAndAnnounced() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		String memberEmail = "end-member-" + marker + "@example.com";
		Session founder = signUp("end-" + marker + "@example.com");
		Session member = signUp(memberEmail);
		JsonNode club = createClub(founder, "CLB Làm vườn " + marker);
		String clubId = club.path("id").asString();
		addMember(clubId, memberEmail);
		String transitions = "/clubs/" + clubId + "/transitions";
		JsonNode event = createEvent(founder, clubId, "Hội chợ hoa", Instant.now().plus(Duration.ofDays(3)));

		HttpResponse<String> blocked = founder.send("POST", transitions, """
			{"action": "DISSOLVE", "reason": "", "version": %d}
			""".formatted(club.path("version").asLong()));
		assertThat(blocked.statusCode()).isEqualTo(422);
		assertThat(json(blocked).path("code").asString()).isEqualTo("CLUB_HAS_OPEN_EVENTS");
		assertThat(json(blocked).path("detail").asString())
			.isEqualTo("Còn 1 sự kiện chưa đóng nên chưa giải thể được CLB: Hội chợ hoa.");
		assertThat(json(founder.send("GET", "/clubs/" + clubId + "/audit-logs?objectType=CLUB", null)).path("totalElements").asInt())
			.isZero();

		String eventPath = "/clubs/" + clubId + "/events/" + event.path("id").asString();
		assertThat(founder.send("POST", eventPath + "/transitions", """
			{"action": "CANCEL", "version": %d, "reason": "CLB dừng hoạt động"}
			""".formatted(event.path("version").asLong())).statusCode()).isEqualTo(200);
		HttpResponse<String> unsettled = founder.send("POST", transitions, """
			{"action": "DISSOLVE", "reason": "", "version": %d}
			""".formatted(club.path("version").asLong()));
		assertThat(json(unsettled).path("code").asString()).isEqualTo("CLUB_HAS_OPEN_EVENTS");
		assertThat(json(unsettled).path("detail").asString()).endsWith("Hội chợ hoa.");
		UUID founderId = accountRepository.findByEmailIgnoreCase("end-" + marker + "@example.com").orElseThrow()
			.getId();
		positionRepository.saveAndFlush(TestPositionFixtures.standing(jdbcTemplate, roleRepository, termApi,
			UUID.fromString(clubId), founderId, PositionRole.TREASURER, ScopeType.CLUB, UUID.fromString(clubId),
			LocalDate.now(ClockConfig.ZONE)));
		String fundPath = "/clubs/" + clubId + "/funds/"
			+ json(founder.send("GET", eventPath, null)).path("fundId").asString();
		assertThat(json(founder.send("GET", fundPath, null)).path("refundOnly").asBoolean()).isTrue();
		assertThat(founder.send("POST", fundPath + "/transitions", "{\"action\": \"SETTLE\", \"version\": 0}")
			.statusCode()).isEqualTo(200);
		JsonNode dissolved = transition(founder, clubId, "DISSOLVE", club.path("version").asLong());
		assertThat(dissolved.path("status").asString()).isEqualTo("DISSOLVED");

		JsonNode log = json(founder.send("GET", "/clubs/" + clubId + "/audit-logs", null)).path("content").get(0);
		assertThat(log.path("action").asString()).isEqualTo("CHANGE_CLUB_STATUS");
		assertThat(log.path("objectLabel").asString()).isEqualTo("CLB Làm vườn " + marker);
		assertThat(log.path("before").path("status").asString()).isEqualTo("ACTIVE");
		assertThat(log.path("after").path("status").asString()).isEqualTo("DISSOLVED");
		assertThat(log.path("reason").asString()).isEqualTo("Lý do đủ dài");
		JsonNode notice = json(member.send("GET", "/me/notifications", null)).path("content").get(0);
		assertThat(notice.path("title").asString()).isEqualTo("CLB Làm vườn " + marker + " đã giải thể");
		assertThat(json(member.send("GET", "/me/notifications/" + notice.path("id").asString(), null)).path("body")
			.asString()).isEqualTo("Lý do: Lý do đủ dài");
		assertThat(json(founder.send("GET", "/me/notifications", null)).path("totalElements").asInt()).isZero();
	}

	@Test
	void statusStaysWhenTheChangeCannotBeLogged() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		String memberEmail = "unlogged-member-" + marker + "@example.com";
		Session founder = signUp("unlogged-" + marker + "@example.com");
		Session member = signUp(memberEmail);
		JsonNode club = createClub(founder, "CLB Kho sách " + marker);
		String clubId = club.path("id").asString();
		addMember(clubId, memberEmail);

		jdbcTemplate.execute(
			"ALTER TABLE audit_log ADD CONSTRAINT audit_log_blocked_ck CHECK (club_id <> '" + clubId + "') NOT VALID");
		try {
			assertThat(founder.send("POST", "/clubs/" + clubId + "/transitions", """
				{"action": "SUSPEND", "reason": "Lý do đủ dài", "version": %d}
				""".formatted(club.path("version").asLong())).statusCode()).isEqualTo(500);
		}
		finally {
			jdbcTemplate.execute("ALTER TABLE audit_log DROP CONSTRAINT audit_log_blocked_ck");
		}

		JsonNode unchanged = json(founder.send("GET", "/clubs/" + clubId, null));
		assertThat(unchanged.path("status").asString()).isEqualTo("ACTIVE");
		assertThat(unchanged.path("version").asLong()).isEqualTo(club.path("version").asLong());
		assertThat(unchanged.path("lastStatusChange").isNull()).isTrue();
		assertThat(json(member.send("GET", "/me/notifications", null)).path("totalElements").asInt()).isZero();
	}

	private JsonNode createEvent(Session author, String clubId, String name, Instant startAt) throws Exception {
		HttpResponse<String> created = author.send("POST", "/clubs/" + clubId + "/events", """
			{"name": "%s", "description": "Mô tả hoạt động\\nmở cho khách.", "startAt": "%s", "endAt": "%s",
			 "format": "OFFLINE", "location": "Hội trường lớn", "capacity": 2, "openToGuests": true,
			 "publicActivity": true}
			""".formatted(name, startAt, startAt.plusSeconds(7200)));
		assertThat(created.statusCode()).isEqualTo(201);
		return json(created);
	}

	private void openRegistration(Session author, String clubId, JsonNode event) throws Exception {
		String path = "/clubs/" + clubId + "/events/" + event.path("id").asString() + "/transitions";
		assertThat(author.send("POST", path, """
			{"action": "OPEN_REGISTRATION", "version": %d}
			""".formatted(event.path("version").asLong())).statusCode()).isEqualTo(200);
	}

	private void moveEvent(String eventId, Instant startAt, Instant endAt) {
		jdbcTemplate.update("UPDATE club_event SET start_at = ?, end_at = ? WHERE id = ?",
			startAt.atOffset(ZoneOffset.UTC), endAt.atOffset(ZoneOffset.UTC), UUID.fromString(eventId));
	}

	private void addMember(String clubId, String email) {
		membershipRepository.saveAndFlush(
			Membership.founder(UUID.fromString(clubId), accountId(email), LocalDate.now().minusDays(1)));
	}

	private UUID accountId(String email) {
		return accountRepository.findByEmailIgnoreCase(email).orElseThrow().getId();
	}

	private JsonNode writeNews(Session author, String path, String title) throws Exception {
		HttpResponse<String> created = author.send("POST", path, """
			{"title": "%s", "body": "Dòng <b>đầu</b> của tin.\\n\\nDòng hai của tin."}
			""".formatted(title));
		assertThat(created.statusCode()).isEqualTo(201);
		return json(created);
	}

	private JsonNode changeNews(Session author, String path, JsonNode current, int expectedStatus) throws Exception {
		HttpResponse<String> response = author.send("POST", path,
			"{\"version\": %d}".formatted(current.path("version").asLong()));
		assertThat(response.statusCode()).isEqualTo(expectedStatus);
		return json(response);
	}

	private void assertNewsClosedToGuests(String clubId, String newsId, String imageUrl) throws Exception {
		HttpResponse<String> hidden = anonymous("/public/clubs/" + clubId + "/news/" + newsId);
		assertThat(hidden.statusCode()).isEqualTo(404);
		assertThat(json(hidden).path("code").asString()).isEqualTo("NEWS_NOT_FOUND");
		assertThat(new Session().download(imageUrl).statusCode()).isEqualTo(404);
		assertThat(names(json(anonymous("/public/clubs/" + clubId + "/news")).path("content"), "id"))
			.doesNotContain(newsId);
	}

	private JsonNode createClub(Session founder, String name) throws Exception {
		HttpResponse<String> created = founder.send("POST", "/clubs", """
			{"name": "%s", "shortName": "TT", "field": "Khác", "description": "Dùng để kiểm tra luồng CLB."}
			""".formatted(name));
		assertThat(created.statusCode()).isEqualTo(201);
		return json(created);
	}

	private static byte[] png(int side) throws Exception {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(side, side, BufferedImage.TYPE_INT_RGB), "png", bytes);
		return bytes.toByteArray();
	}

	private static List<String> names(JsonNode rows, String property) {
		return IntStream.range(0, rows.size())
			.mapToObj(index -> rows.get(index).path(property).asString())
			.toList();
	}

	private JsonNode transition(Session session, String clubId, String action, long version) throws Exception {
		HttpResponse<String> response = session.send("POST", "/clubs/" + clubId + "/transitions", """
			{"action": "%s", "reason": "Lý do đủ dài", "version": %d}
			""".formatted(action, version));
		assertThat(response.statusCode()).isEqualTo(200);
		return json(response);
	}

	private static String settingsBody(int inviteLinkDays, long version) {
		return """
			{"probationStep": true, "contributionLeaderboardEnabled": false, "inviteLinkDays": %d,
			 "registrationCancelHours": 24, "rescheduleConfirmHours": 48, "attendanceLeadMinutes": 15,
			 "attendanceQrRotateSeconds": 30, "attendanceEditHours": 48, "taskReminderDays": 1,
			 "taskOverloadThreshold": 5, "expenseReceiptThreshold": 200000, "advanceSettleDays": 14,
			 "semester1Start": "09-01", "semester2Start": "02-01", "summerStart": null, "version": %d}
			""".formatted(inviteLinkDays, version);
	}

	private Session signUp(String email) throws Exception {
		Session session = new Session();
		session.send("GET", "/me", null);
		String credentials = """
			{"fullName": "Nguyễn An", "email": "%s", "password": "matkhau123", %s}
			""".formatted(email, StudentFixtures.fields(email));
		assertThat(session.send("POST", "/auth/register", credentials).statusCode()).isEqualTo(201);
		Account account = accountRepository.findByEmailIgnoreCase(email).orElseThrow();
		account.activate();
		accountRepository.saveAndFlush(account);
		assertThat(session.send("POST", "/auth/login", credentials).statusCode()).isEqualTo(200);
		return session;
	}

	private HttpResponse<String> anonymous(String path) throws Exception {
		return new Session().send("GET", path, null);
	}

	private JsonNode json(HttpResponse<String> response) {
		return jsonMapper.readTree(response.body());
	}

	private final class Session {

		private final CookieManager cookies = new CookieManager();

		private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

		HttpResponse<String> send(String method, String path, String body) throws Exception {
			return client.send(request("/api/v1" + path)
				.header("Content-Type", "application/json")
				.method(method, body == null
					? HttpRequest.BodyPublishers.noBody()
					: HttpRequest.BodyPublishers.ofString(body))
				.build(), HttpResponse.BodyHandlers.ofString());
		}

		HttpResponse<String> upload(String path, String fileName, byte[] content) throws Exception {
			String boundary = "clubee-boundary";
			ByteArrayOutputStream body = new ByteArrayOutputStream();
			body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + fileName
				+ "\"\r\nContent-Type: image/png\r\n\r\n").getBytes(StandardCharsets.UTF_8));
			body.write(content);
			body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
			return client.send(request("/api/v1" + path)
				.header("Content-Type", "multipart/form-data; boundary=" + boundary)
				.POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
				.build(), HttpResponse.BodyHandlers.ofString());
		}

		HttpResponse<byte[]> download(String url) throws Exception {
			return client.send(request(url).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
		}

		private HttpRequest.Builder request(String path) {
			HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
			cookies.getCookieStore().getCookies().stream()
				.filter(cookie -> cookie.getName().equals("XSRF-TOKEN"))
				.map(HttpCookie::getValue)
				.findFirst()
				.ifPresent(token -> request.header("X-XSRF-TOKEN", token));
			return request;
		}

	}

}
