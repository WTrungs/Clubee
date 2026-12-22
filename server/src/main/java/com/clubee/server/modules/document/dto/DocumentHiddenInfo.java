package com.clubee.server.modules.document.dto;

import java.time.Instant;

public record DocumentHiddenInfo(
		DocumentPersonRef by,
		Instant at,
		String reason) {

}
