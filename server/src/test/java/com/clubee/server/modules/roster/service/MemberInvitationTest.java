package com.clubee.server.modules.roster.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.modules.roster.entity.InvitationStatus;
import com.clubee.server.modules.roster.entity.MemberInvitation;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class MemberInvitationTest {

	private static final Instant NOW = Instant.parse("2026-12-28T03:00:00Z");

	private static final UUID ACTOR = UUID.randomUUID();

	@Test
	void expiryIsExclusive() {
		MemberInvitation link = MemberInvitation.link(UUID.randomUUID(), "token", ACTOR, NOW);

		assertThat(link.statusAt(NOW.minusSeconds(1))).isEqualTo(InvitationStatus.ACTIVE);
		assertThat(link.statusAt(NOW)).isEqualTo(InvitationStatus.EXPIRED);
	}

	@Test
	void revokedWinsOverUsedAndUsedWinsOverExpired() {
		MemberInvitation email = MemberInvitation.email(UUID.randomUUID(), "token", "an@example.com", ACTOR,
			NOW.plus(Duration.ofDays(7)));
		ReflectionTestUtils.setField(email, "useCount", 1);

		assertThat(email.statusAt(NOW)).isEqualTo(InvitationStatus.USED);
		assertThat(email.statusAt(NOW.plus(Duration.ofDays(8)))).isEqualTo(InvitationStatus.USED);
		email.revoke(ACTOR, NOW);
		assertThat(email.statusAt(NOW)).isEqualTo(InvitationStatus.REVOKED);
	}

	@Test
	void linksStayActiveAfterBeingUsed() {
		MemberInvitation link = MemberInvitation.link(UUID.randomUUID(), "token", ACTOR, NOW.plusSeconds(60));
		ReflectionTestUtils.setField(link, "useCount", 12);

		assertThat(link.statusAt(NOW)).isEqualTo(InvitationStatus.ACTIVE);
	}

	@Test
	void emailInvitationsMatchTheirAddressOnly() {
		MemberInvitation email = MemberInvitation.email(UUID.randomUUID(), "token", "an@example.com", ACTOR, NOW);

		assertThat(email.isFor("An@Example.com")).isTrue();
		assertThat(email.isFor("binh@example.com")).isFalse();
		assertThat(MemberInvitation.link(UUID.randomUUID(), "token", ACTOR, NOW).isFor("binh@example.com")).isTrue();
	}

	@Test
	void tokensAreLongAndDistinct() {
		Set<String> tokens = IntStream.range(0, 200).mapToObj(index -> InvitationTokens.next())
			.collect(Collectors.toSet());

		assertThat(tokens).hasSize(200).allMatch(token -> token.matches("[0-9a-f]{32}"));
	}

}
