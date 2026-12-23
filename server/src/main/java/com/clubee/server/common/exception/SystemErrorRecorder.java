package com.clubee.server.common.exception;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
@RequiredArgsConstructor
public class SystemErrorRecorder {
	private final JdbcTemplate jdbc;

	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void record() {
		try {
			jdbc.update("INSERT INTO system_error_observation (id) VALUES (?)", UUID.randomUUID());
		}
		catch (RuntimeException ex) {
			log.warn("Could not record system error: {}", ex.getClass().getSimpleName());
		}
	}
}
