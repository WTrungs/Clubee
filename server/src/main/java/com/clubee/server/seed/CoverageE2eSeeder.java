package com.clubee.server.seed;

import com.clubee.server.modules.account.api.AccountProvisioning;
import com.clubee.server.modules.club.api.ClubProvisioning;
import com.clubee.server.modules.event.api.EventProvisioning;
import com.clubee.server.modules.finance.api.FinanceProvisioning;
import com.clubee.server.modules.term.api.TermHistoryProvisioning;
import com.clubee.server.modules.term.api.TermProvisioning;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Profile("dev & e2e")
@Order(2)
class CoverageE2eSeeder implements ApplicationRunner {
	private final AccountProvisioning accounts;
	private final ClubProvisioning clubs;
	private final TermProvisioning terms;
	private final TermHistoryProvisioning histories;
	private final EventProvisioning events;
	private final FinanceProvisioning finance;
	private final JdbcTemplate jdbc;
	private final SeedClock clock;

	CoverageE2eSeeder(AccountProvisioning accounts, ClubProvisioning clubs, TermProvisioning terms,
		TermHistoryProvisioning histories, EventProvisioning events, FinanceProvisioning finance,
		JdbcTemplate jdbc, SeedClock clock) {
		this.accounts = accounts;
		this.clubs = clubs;
		this.terms = terms;
		this.histories = histories;
		this.events = events;
		this.finance = finance;
		this.jdbc = jdbc;
		this.clock = clock;
	}

	@Override
	public void run(ApplicationArguments args) {
		UUID owner = accounts.findIdByEmail(SeedKeys.EMAIL_ANH).orElseThrow();
		UUID club = clubs.findIdByName("CLB Guitar Sinh viên").orElseThrow();
		Instant now = clock.now();
		Timestamp created = Timestamp.from(now.minusSeconds(3600));
		Timestamp expired = Timestamp.from(now.minusSeconds(1800));
		jdbc.update("""
			INSERT INTO account_token (id, account_id, purpose, token_hash, expires_at, created_at, updated_at, version)
			VALUES (?, ?, 'RESET_PASSWORD', ?, ?, ?, ?, 0) ON CONFLICT DO NOTHING
			""", fixtureId("reset", owner), owner, hash(owner.toString()), expired, created, created);
		jdbc.update("""
			INSERT INTO member_invitation (id, club_id, kind, token, created_by, expires_at, use_count, created_at, updated_at, version)
			VALUES (?, ?, 'LINK', ?, ?, ?, 0, ?, ?, 0) ON CONFLICT DO NOTHING
			""", fixtureId("invitation", club), club, club.toString(), owner, expired, created, created);
		terms.createClosedTermIfMissing(club, "Nhiệm kỳ thiếu snapshot kiểm thử",
			clock.day(-800), clock.day(-440), owner);
		UUID archived = terms.createClosedTermIfMissing(club, "Nhiệm kỳ lưu trữ kiểm thử",
			clock.day(-1200), clock.day(-900), owner);
		events.createEventIfMissing(new EventProvisioning.SeedEvent(club, "CLB Guitar Sinh viên",
			"Buổi diễn lưu trữ kiểm thử", "Sự kiện trong nhiệm kỳ đã đóng.",
			clock.dayAt(-1000, 18), clock.dayAt(-1000, 20), "OFFLINE", "Hội trường", null,
			100, clock.dayAt(-1001, 18), false, false, "CLOSED", owner, owner, owner, false, null));
		UUID fund = finance.ensureGeneralFund(club);
		finance.addIncomeIfMissing(fund, 100000, "OTHER_INCOME", "Thu quỹ lưu trữ kiểm thử",
			clock.day(-1000), owner, clock.dayAt(-1000, 12));
		histories.captureIfMissing(club, archived);
	}

	private static UUID fixtureId(String kind, UUID id) {
		return UUID.nameUUIDFromBytes(("e2e-" + kind + "-" + id).getBytes(StandardCharsets.UTF_8));
	}

	private static String hash(String value) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}
}
