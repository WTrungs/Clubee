package com.clubee.server.seed;

import com.clubee.server.modules.term.api.TermHistoryProvisioning;
import com.clubee.server.modules.term.api.TermProvisioning;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class TermSeeder {

	private static final Logger log = LoggerFactory.getLogger(TermSeeder.class);

	private final TermProvisioning termProvisioning;

	private final TermHistoryProvisioning histories;

	private final SeedClock clock;

	public TermSeeder(TermProvisioning termProvisioning, TermHistoryProvisioning histories, SeedClock clock) {
		this.termProvisioning = termProvisioning;
		this.histories = histories;
		this.clock = clock;
	}

	public void captureHistory(SeedContext context) {
		context.findClub(SeedKeys.CLUB_GUITAR).ifPresent(guitarId ->
			histories.captureIfMissing(guitarId, context.term(SeedKeys.TERM_GUITAR_2025)));
	}

	public void seed(SeedContext context) {
		context.findClub(SeedKeys.CLUB_GUITAR).ifPresent(guitarId -> {
			UUID anhId = context.account(SeedKeys.EMAIL_ANH);
			UUID running = termProvisioning.configureRunningTerm(guitarId, "Nhiệm kỳ 2026–2027",
				clock.day(-64), clock.day(300));
			UUID closed = termProvisioning.createClosedTermIfMissing(guitarId, "Nhiệm kỳ 2025–2026",
				clock.day(-430), clock.day(-65), anhId);
			context.putTerm(SeedKeys.TERM_GUITAR_2026, running);
			context.putTerm(SeedKeys.TERM_GUITAR_2025, closed);
		});
		context.findClub(SeedKeys.CLUB_ENGLISH).ifPresent(englishId -> {
			UUID running = termProvisioning.configureRunningTerm(englishId, "Nhiệm kỳ 2026",
				clock.day(-300), clock.day(57));
			context.putTerm(SeedKeys.TERM_ENGLISH_2026, running);
		});
		context.findClub(SeedKeys.CLUB_VOLUNTEER).ifPresent(volunteerId -> {
			UUID running = termProvisioning.configureRunningTerm(volunteerId, "Nhiệm kỳ 2025–2027",
				clock.day(-400), clock.day(330));
			context.putTerm(SeedKeys.TERM_VOLUNTEER_2025, running);
		});
		log.info("Seed nhiệm kỳ hoàn tất");
	}

}
