package com.clubee.server.modules.document.dto;

import java.util.UUID;

public record DocumentOwnerRef(
		String type,
		UUID id,
		String name) {

}
