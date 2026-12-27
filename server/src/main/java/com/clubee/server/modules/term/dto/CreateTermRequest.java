package com.clubee.server.modules.term.dto;

public record CreateTermRequest(String name, String startOn, String endOn) {

	public CreateTermRequest {
		name = name == null ? "" : name.trim();
	}

}
