package com.clubee.server.seed;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class SeedClock {

	public static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

	private final Clock clock;

	public SeedClock(Clock clock) {
		this.clock = clock;
	}

	public LocalDate today() {
		return LocalDate.now(clock.withZone(VN));
	}

	public LocalDate day(int offsetDays) {
		return today().plusDays(offsetDays);
	}

	public Instant dayAt(int offsetDays, int hour) {
		return dayAt(offsetDays, hour, 0);
	}

	public Instant dayAt(int offsetDays, int hour, int minute) {
		LocalDate date = day(offsetDays);
		return ZonedDateTime.of(date.getYear(), date.getMonthValue(), date.getDayOfMonth(), hour, minute, 0, 0, VN)
			.toInstant();
	}

	public Instant now() {
		return Instant.now(clock);
	}

}
