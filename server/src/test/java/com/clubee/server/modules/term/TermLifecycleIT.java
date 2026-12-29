package com.clubee.server.modules.term;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.finance.entity.FinanceCategory;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.repository.FinanceTransactionRepository;
import com.clubee.server.modules.finance.repository.FundRepository;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.repository.MembershipRepository;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.term.api.TermApi;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfig.class)
class TermLifecycleIT {
    @LocalServerPort int port;
    @Autowired AccountRepository accounts;
    @Autowired MembershipRepository memberships;
    @Autowired ClubAccess access;
    @Autowired TermApi terms;
    @Autowired FundRepository funds;
    @Autowired FinanceTransactionRepository transactions;
    @Autowired PasswordEncoder encoder;
    @Autowired JsonMapper json;
    @Autowired JdbcTemplate jdbc;

    @Test
    void lifecycleOverHttpPersistsVersionsTransfersAuthorityAndFreezesHistory() throws Exception {
        var club = UUID.randomUUID();
        var outgoing = member(club);
        var incoming = member(club);
        var today = LocalDate.now(ClockConfig.ZONE);
        var current = terms.startFirstTerm(club, today.minusDays(30), outgoing.id());
        access.initializeRoles(club);
        access.assignFounder(club, outgoing.id(), current.startOn(), current.endOn());
        var fund = funds.saveAndFlush(Fund.general(club));
        transactions.saveAndFlush(FinanceTransaction.income(fund, 1000, FinanceCategory.MEMBER_DUES,
            "Thu trước chuyển nhiệm kỳ", today.minusDays(2), outgoing.id(), Instant.now()));
        var oldBoard = signedIn(outgoing);
        var newBoard = signedIn(incoming);
        var base = "/clubs/" + club;

        var prepared = oldBoard.call("POST", base + "/terms", Map.of("name", "Nhiệm kỳ kế tiếp",
            "startOn", today.plusDays(30).toString(), "endOn", today.plusYears(2).toString()), 201);
        var nextId = prepared.path("id").asString();
        var edit = Map.of("name", "Nhiệm kỳ tiếp nhận", "version", prepared.path("version").asLong());
        var updated = oldBoard.call("PATCH", base + "/terms/" + nextId, edit, 200);
        assertThat(updated.path("version").asLong()).isGreaterThan(prepared.path("version").asLong());
        oldBoard.error("PATCH", base + "/terms/" + nextId, edit, 409, "VERSION_CONFLICT");
        assertThat(oldBoard.call("GET", base + "/terms/" + nextId, null, 200).path("name").asString())
            .isEqualTo("Nhiệm kỳ tiếp nhận");
        newBoard.error("PATCH", base + "/terms/" + nextId, edit, 403, "FORBIDDEN");
        oldBoard.error("GET", base + "/terms/" + nextId + "/overview", null, 422, "TERM_NOT_STARTED");

        var running = oldBoard.call("GET", base + "/terms/" + current.id(), null, 200);
        var extension = Map.of("endOn", current.endOn().plusDays(30).toString(), "reason", "Lùi lịch đại hội nhiệm kỳ",
            "version", running.path("version").asLong());
        var extended = oldBoard.call("POST", base + "/terms/" + current.id() + "/extensions", extension, 200);
        oldBoard.error("POST", base + "/terms/" + current.id() + "/extensions", extension, 409, "VERSION_CONFLICT");
        assertThat(extended.path("extensions").size()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select end_on from position_assignment where club_id = ? and account_id = ?",
            LocalDate.class, club, outgoing.id())).isEqualTo(current.endOn().plusDays(30));

        var started = oldBoard.call("POST", base + "/handovers", Map.of("fromTermId", current.id(), "toTermId", nextId), 201);
        var session = base + "/handovers/" + started.path("id").asString();
        var election = Map.of("appointments", List.of(Map.of("role", "PRESIDENT", "userId", incoming.id())),
            "version", started.path("version").asLong());
        oldBoard.call("PUT", session + "/appointments", election, 200);
        oldBoard.error("PUT", session + "/appointments", election, 409, "VERSION_CONFLICT");
        newBoard.error("GET", session + "/appointments", null, 403, "FORBIDDEN");
        newBoard.error("POST", base + "/terms", Map.of("name", "Chưa có quyền nhiệm kỳ",
            "startOn", today.plusYears(2).toString(), "endOn", today.plusYears(3).toString()), 403, "FORBIDDEN");
        var pending = oldBoard.call("GET", session, null, 200);
        oldBoard.error("POST", session + "/transitions", Map.of("action", "COMPLETE", "version", pending.path("version").asLong()),
            422, "HANDOVER_BLOCKED");

        var item = newBoard.call("GET", session + "/items?kind=FUND", null, 200).path("content").get(0);
        var confirmation = Map.of("items", List.of(Map.of("itemId", item.path("id").asString(), "version", item.path("version").asLong())));
        newBoard.call("POST", session + "/confirmations", confirmation, 200);
        transactions.saveAndFlush(FinanceTransaction.income(fund, 2000, FinanceCategory.MEMBER_DUES,
            "Nguồn đổi sau xác nhận", today.minusDays(2), outgoing.id(), Instant.now()));
        newBoard.error("POST", session + "/confirmations", confirmation, 409, "VERSION_CONFLICT");
        var changed = newBoard.call("GET", session + "/items?kind=FUND", null, 200).path("content").get(0);
        assertThat(changed.path("status").asString()).isEqualTo("PENDING");
        assertThat(changed.path("confirmedBy").isNull()).isTrue();
        newBoard.call("POST", session + "/confirmations", Map.of("items", List.of(Map.of("itemId", changed.path("id").asString(),
            "version", changed.path("version").asLong()))), 200);
        var ready = oldBoard.call("GET", session, null, 200);
        assertThat(ready.path("blockers").isEmpty()).isTrue();
        var done = oldBoard.call("POST", session + "/transitions", Map.of("action", "COMPLETE", "version", ready.path("version").asLong()), 200);
        assertThat(done.path("status").asString()).isEqualTo("COMPLETED");
        assertThat(done.path("fromTerm").path("endOn").asString()).isEqualTo(today.minusDays(1).toString());
        assertThat(done.path("toTerm").path("startOn").asString()).isEqualTo(today.toString());
        oldBoard.error("GET", session, null, 403, "FORBIDDEN");
        oldBoard.error("POST", base + "/terms", Map.of("name", "Đã mất quyền nhiệm kỳ",
            "startOn", today.plusYears(2).toString(), "endOn", today.plusYears(3).toString()), 403, "FORBIDDEN");
        assertThat(newBoard.call("GET", base + "/terms/" + nextId, null, 200).path("allowedActions"))
            .anySatisfy(action -> assertThat(action.asString()).isEqualTo("EXTEND"));
        assertThat(jdbc.queryForObject("select count(*) from term where club_id = ? and status in ('RUNNING','HANDING_OVER')",
            Long.class, club)).isEqualTo(1L);

        var history = oldBoard.call("GET", base + "/terms/" + current.id() + "/overview", null, 200);
        var ledger = oldBoard.call("GET", base + "/terms/" + current.id() + "/ledger", null, 200);
        assertThat(history.path("capturedAt").isNull()).isFalse();
        assertThat(history.path("generalFund").path("closingBalance").asLong()).isEqualTo(3000);
        assertThat(ledger.path("totalElements").asInt()).isEqualTo(2);
        transactions.saveAndFlush(FinanceTransaction.income(fund, 4000, FinanceCategory.MEMBER_DUES,
            "Ghi sổ sau đóng kỳ", today.minusDays(2), incoming.id(), Instant.now()));
        assertThat(newBoard.call("GET", base + "/terms/" + current.id() + "/overview", null, 200)).isEqualTo(history);
        assertThat(oldBoard.call("GET", base + "/terms/" + current.id() + "/ledger", null, 200)).isEqualTo(ledger);
        assertThat(jdbc.queryForObject("select count(*) from term_history where club_id = ?", Long.class, club)).isEqualTo(1L);
    }

    @Test
    void httpBoundariesRequireSessionMembershipClubScopeAndCsrf() throws Exception {
        var club = UUID.randomUUID();
        var actor = member(club);
        var outsider = member(UUID.randomUUID());
        var today = LocalDate.now(ClockConfig.ZONE);
        var current = terms.startFirstTerm(club, today.minusDays(30), actor.id());
        access.initializeRoles(club);
        access.assignFounder(club, actor.id(), current.startOn(), current.endOn());
        var base = "/clubs/" + club + "/terms";
        var anonymous = new Browser();
        anonymous.error("GET", base, null, 401, "UNAUTHENTICATED");
        var stranger = signedIn(outsider);
        for (var path : List.of(base, base + "/" + current.id(), base + "/" + current.id() + "/overview",
            base + "/" + current.id() + "/ledger")) {
            stranger.error("GET", path, null, 403, "NOT_A_MEMBER");
        }
        var owner = signedIn(actor);
        owner.error("GET", base + "/" + UUID.randomUUID() + "/overview", null, 404, "TERM_NOT_FOUND");
        var body = Map.of("name", "Nhiệm kỳ bảo vệ CSRF", "startOn", today.plusDays(30).toString(), "endOn", today.plusYears(2).toString());
        var denied = owner.send("POST", base, body, false);
        assertThat(denied.statusCode()).isEqualTo(403);
        assertThat(json.readTree(denied.body()).path("code").asString()).isEqualTo("CSRF");
        assertThat(owner.call("GET", base, null, 200).size()).isEqualTo(1);
        assertThat(owner.call("POST", base, body, 201).path("status").asString()).isEqualTo("PREPARING");
    }

    private Actor member(UUID club) {
        var password = UUID.randomUUID().toString();
        var email = "lifecycle" + UUID.randomUUID() + "@example.test";
        var account = Account.register(email, "Thành viên nghiệm thu", encoder.encode(password));
        account.activate();
        var id = accounts.saveAndFlush(account).getId();
        memberships.saveAndFlush(Membership.of(club, id, MemberStatus.ACTIVE, LocalDate.now(ClockConfig.ZONE).minusDays(30), null, null));
        return new Actor(id, email, password);
    }

    private Browser signedIn(Actor actor) throws Exception {
        var browser = new Browser();
        browser.send("GET", "/me", null, true);
        browser.call("POST", "/auth/login", Map.of("email", actor.email(), "password", actor.password()), 200);
        browser.call("GET", "/me", null, 200);
        assertThat(browser.cookies.getCookieStore().getCookies()).anySatisfy(cookie -> assertThat(cookie.getName()).isEqualTo("SESSION"));
        return browser;
    }

    private class Browser {
        private final CookieManager cookies = new CookieManager();
        private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

        HttpResponse<String> send(String method, String path, Object body, boolean csrf) throws Exception {
            var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
            if (csrf && !method.equals("GET")) cookies.getCookieStore().getCookies().stream()
                .filter(cookie -> cookie.getName().equals("XSRF-TOKEN")).findFirst()
                .ifPresent(cookie -> request.header("X-XSRF-TOKEN", cookie.getValue()));
            return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        }

        JsonNode call(String method, String path, Object body, int status) throws Exception {
            var response = send(method, path, body, true);
            assertThat(response.statusCode()).as("%s %s", method, path).isEqualTo(status);
            return json.readTree(response.body());
        }

        void error(String method, String path, Object body, int status, String code) throws Exception {
            assertThat(call(method, path, body, status).path("code").asString()).isEqualTo(code);
        }
    }

    private record Actor(UUID id, String email, String password) {}
}
