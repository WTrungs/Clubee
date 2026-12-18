package com.clubee.server.seed;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class SeedRunner implements ApplicationRunner {

	private final AccountSeeder accountSeeder;

	private final ClubSeeder clubSeeder;

	public SeedRunner(AccountSeeder accountSeeder, ClubSeeder clubSeeder) {
		this.accountSeeder = accountSeeder;
		this.clubSeeder = clubSeeder;
	}

	@Override
	public void run(ApplicationArguments args) {
		accountSeeder.seed();
		clubSeeder.seed();
	}

}
