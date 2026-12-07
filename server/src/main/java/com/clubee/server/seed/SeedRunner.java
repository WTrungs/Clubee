package com.clubee.server.seed;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class SeedRunner implements ApplicationRunner {

	private final AccountSeeder accountSeeder;

	public SeedRunner(AccountSeeder accountSeeder) {
		this.accountSeeder = accountSeeder;
	}

	@Override
	public void run(ApplicationArguments args) {
		accountSeeder.seed();
	}

}
