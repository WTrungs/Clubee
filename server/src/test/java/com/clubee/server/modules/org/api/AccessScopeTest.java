package com.clubee.server.modules.org.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccessScopeTest {

	@Test
	void factoriesBuildConsistentScopes() {
		UUID eventId = UUID.randomUUID();
		UUID subcommitteeId = UUID.randomUUID();

		assertThat(AccessScope.club().id()).isNull();
		assertThat(AccessScope.event(eventId).eventId()).isEqualTo(eventId);
		assertThat(AccessScope.subcommittee(subcommitteeId, eventId).eventId()).isEqualTo(eventId);
		assertThat(AccessScope.department(eventId).eventId()).isNull();
	}

	@Test
	void rejectsScopesThatPointAtTwoPlaces() {
		UUID first = UUID.randomUUID();
		UUID second = UUID.randomUUID();

		assertThatThrownBy(() -> new AccessScope(AccessScope.Kind.EVENT, first, second))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new AccessScope(AccessScope.Kind.CLUB, first, null))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> AccessScope.subcommittee(first, null)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new AccessScope(AccessScope.Kind.DEPARTMENT, first, second))
			.isInstanceOf(IllegalArgumentException.class);
	}

}
