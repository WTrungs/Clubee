package com.clubee.server.modules.club.api;

import java.time.Instant;
import java.util.UUID;

public sealed interface OpenActivity permits OpenEvent, OpenRecruitment {

	UUID id();

	UUID clubId();

	String name();

	Instant deadline();

}
