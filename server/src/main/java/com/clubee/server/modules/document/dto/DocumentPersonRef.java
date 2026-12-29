package com.clubee.server.modules.document.dto;

import java.util.UUID;

public record DocumentPersonRef(
		UUID id,
		String fullName) {

}
