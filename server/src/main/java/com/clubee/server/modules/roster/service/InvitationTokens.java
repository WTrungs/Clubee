package com.clubee.server.modules.roster.service;

import java.security.SecureRandom;
import java.util.HexFormat;

final class InvitationTokens {

	private static final int BYTES = 16;

	private static final SecureRandom RANDOM = new SecureRandom();

	private InvitationTokens() {
	}

	static String next() {
		byte[] value = new byte[BYTES];
		RANDOM.nextBytes(value);
		return HexFormat.of().formatHex(value);
	}

}
