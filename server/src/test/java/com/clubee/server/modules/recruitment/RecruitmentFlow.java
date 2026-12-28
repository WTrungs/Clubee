package com.clubee.server.modules.recruitment;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.StudentFixtures;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.file.service.InMemoryObjectStoreConfig;
import com.clubee.server.modules.member.api.MainDepartment;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipExit;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.member.api.MembershipSeed;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfig.class, InMemoryObjectStoreConfig.class})
abstract class RecruitmentFlow {
    static final LocalDate TODAY = LocalDate.now(ClockConfig.ZONE);
    static final String QUESTION = "Vì sao bạn muốn tham gia CLB?";

    @LocalServerPort private int port;
    @Autowired AccountRepository accounts;
    @Autowired MembershipProvisioning memberships;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;

    Club newClub() throws Exception {
        var marker = UUID.randomUUID().toString().substring(0, 8);
        var president = signUp("rec-president-" + marker + "@example.com", "Lê Chủ Nhiệm");
        var id = expect(201, president.send("POST", "/clubs", """
            {"name": "CLB Tuyển %s", "shortName": "CT", "field": "Học thuật", "description": "Câu lạc bộ thử tuyển thành viên."}
            """.formatted(marker))).path("id").asString();
        jdbc.update("update club set founded_on = ? where id = ?", TODAY.minusDays(400), UUID.fromString(id));
        return new Club(id, marker, president);
    }

    Department department(Club club, String name) throws Exception {
        var created = expect(201, club.president.send("POST", club.path("/departments"), "{\"name\": \"%s\", \"description\": \"\"}".formatted(name)));
        return new Department(created.path("id").asString(), name);
    }

    Session person(Club club, String key, String fullName) throws Exception {
        return signUp("rec-" + key + "-" + club.marker + "@example.com", fullName);
    }

    Session member(Club club, String key, String fullName, Department department, MemberStatus status) throws Exception {
        var session = person(club, key, fullName);
        enroll(club, session, department, status);
        return session;
    }

    void enroll(Club club, Session session, Department department, MemberStatus status) {
        memberships.createIfMissing(new MembershipSeed(club.uuid(), accountId(session), status, TODAY.minusDays(60), null, main(department),
            null, null, null, null, null, null, null, accountId(club.president)));
    }

    void enrollFormer(Club club, Session session, Department department, MembershipExit exitKind, String reason) {
        memberships.createIfMissing(new MembershipSeed(club.uuid(), accountId(session), MemberStatus.LEFT, TODAY.minusDays(200),
            TODAY.minusDays(100), main(department), null, null, null, null, null, exitKind, reason, accountId(club.president)));
    }

    Drive drive(Club club, List<String> rounds, List<Session> judges, Quota... quotas) throws Exception {
        var opensAt = Instant.now().plusSeconds(3600);
        var created = expect(201, club.president.send("POST", club.path("/recruitments"), """
            {"name": "Tuyển thành viên K%s", "description": "Đợt tuyển kiểm thử.", "opensAt": "%s", "closesAt": "%s", "quotas": [%s],
            "rounds": [%s], "questions": [{"id": null, "text": "%s", "required": true}], "judgeIds": [%s], "criteria": []}
            """.formatted(club.marker, opensAt, opensAt.plusSeconds(86400),
            Arrays.stream(quotas).map(quota -> "{\"departmentId\": \"%s\", \"quota\": %d}".formatted(quota.department.id, quota.places))
                .collect(Collectors.joining(", ")),
            rounds.stream().map(name -> "{\"id\": null, \"name\": \"%s\"}".formatted(name)).collect(Collectors.joining(", ")), QUESTION,
            judges.stream().map(judge -> quoted(accountId(judge).toString())).collect(Collectors.joining(", ")))));
        var roundIds = new ArrayList<String>();
        created.path("rounds").forEach(round -> roundIds.add(round.path("id").asString()));
        return new Drive(created.path("id").asString(), club, roundIds, created.path("questions").path(0).path("id").asString());
    }

    Drive openDrive(Club club, List<String> rounds, List<Session> judges, Quota... quotas) throws Exception {
        var drive = drive(club, rounds, judges, quotas);
        opened(drive);
        return drive;
    }

    void opened(Drive drive) {
        jdbc.update("update recruitment set opens_at = now() - interval '2 days', closes_at = now() + interval '2 days' where id = ?", drive.uuid());
    }

    void deadlinePassed(Drive drive) {
        jdbc.update("update recruitment set opens_at = now() - interval '3 days', closes_at = now() - interval '1 minute' where id = ?", drive.uuid());
    }

    HttpResponse<String> submit(Drive drive, Session applicant, Department... choices) throws Exception {
        return applicant.send("POST", "/recruitments/" + drive.id + "/applications", """
            {"choices": [%s], "answers": [{"questionId": "%s", "text": "Muốn học cùng mọi người."}]}
            """.formatted(Arrays.stream(choices).map(choice -> quoted(choice.id)).collect(Collectors.joining(", ")), drive.questionId));
    }

    String apply(Drive drive, Session applicant, Department... choices) throws Exception {
        return expect(201, submit(drive, applicant, choices)).path("id").asString();
    }

    JsonNode recruitment(Drive drive) throws Exception {
        return expect(200, drive.club.president.get(drive.path("")));
    }

    void dissolve(Club club) {
        jdbc.update("update club set status = 'DISSOLVED' where id = ?", club.uuid());
    }

    void collectStudentIds(Club club, boolean collects) {
        jdbc.update("update club set collects_student_id = ? where id = ?", collects, club.uuid());
    }

    long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    List<Integer> together(Callable<HttpResponse<String>> one, Callable<HttpResponse<String>> two) throws Exception {
        var gate = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var running = List.of(one, two).stream().map(call -> executor.submit(() -> {
                gate.await();
                return call.call().statusCode();
            })).toList();
            gate.countDown();
            return List.of(running.get(0).get(30, TimeUnit.SECONDS), running.get(1).get(30, TimeUnit.SECONDS));
        }
    }

    UUID accountId(Session session) {
        return accounts.findByEmailIgnoreCase(session.email).orElseThrow().getId();
    }

    JsonNode expect(int status, HttpResponse<String> response) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        return json.readTree(response.body());
    }

    String code(int status, HttpResponse<String> response) {
        return expect(status, response).path("code").asString();
    }

    static List<String> texts(JsonNode values) {
        var texts = new ArrayList<String>();
        values.forEach(value -> texts.add(value.asString()));
        return texts;
    }

    static List<String> texts(JsonNode rows, String... path) {
        var texts = new ArrayList<String>();
        rows.forEach(row -> {
            var node = row;
            for (var step : path) node = node.path(step);
            texts.add(node.asString());
        });
        return texts;
    }

    static String quoted(String value) {
        return value == null ? "null" : "\"" + value + "\"";
    }

    Session signUp(String email, String fullName) throws Exception {
        var session = new Session(email);
        session.send("GET", "/me", null);
        var credentials = """
            {"fullName": "%s", "email": "%s", "password": "matkhau123", %s}
            """.formatted(fullName, email, StudentFixtures.fields(email));
        assertThat(session.send("POST", "/auth/register", credentials).statusCode()).isEqualTo(201);
        Account account = accounts.findByEmailIgnoreCase(email).orElseThrow();
        account.activate();
        accounts.saveAndFlush(account);
        assertThat(session.send("POST", "/auth/login", credentials).statusCode()).isEqualTo(200);
        return session;
    }

    private static MainDepartment main(Department department) {
        return department == null ? null : new MainDepartment(UUID.fromString(department.id), department.name);
    }

    record Department(String id, String name) {
    }

    record Quota(Department department, int places) {
    }

    record Club(String id, String marker, Session president) {
        UUID uuid() {
            return UUID.fromString(id);
        }

        String path(String suffix) {
            return "/clubs/" + id + suffix;
        }
    }

    record Drive(String id, Club club, List<String> roundIds, String questionId) {
        UUID uuid() {
            return UUID.fromString(id);
        }

        String path(String suffix) {
            return pathIn(club, suffix);
        }

        String pathIn(Club other, String suffix) {
            return other.path("/recruitments/" + id + suffix);
        }
    }

    final class Session {
        final String email;
        private final CookieManager cookies = new CookieManager();
        private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

        private Session(String email) {
            this.email = email;
        }

        HttpResponse<String> get(String path) throws Exception {
            return send("GET", path, null);
        }

        HttpResponse<String> send(String method, String path, String body) throws Exception {
            var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path)).header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
            cookies.getCookieStore().getCookies().stream().filter(cookie -> cookie.getName().equals("XSRF-TOKEN")).map(HttpCookie::getValue)
                .findFirst().ifPresent(token -> request.header("X-XSRF-TOKEN", token));
            return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        }
    }
}
