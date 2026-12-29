package com.clubee.server.common.security;

import java.util.Collection;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ClubMutationLock {

	private final JdbcTemplate jdbc;

	public ClubMutationLock(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public void acquire(UUID clubId) {
		jdbc.query("select pg_advisory_xact_lock(hashtextextended(?, 20261222))",
			result -> null, Objects.requireNonNull(clubId).toString());
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public void acquireAll(Collection<UUID> clubIds) {
		clubIds.stream().distinct().sorted().forEach(this::acquire);
	}
}
