package com.clubee.server.modules.member.api;

public enum MemberInfoField {

	DISPLAY_TITLE("displayTitle"),
	INTERNAL_NOTE("internalNote"),
	JOINED_ON("joinedOn");

	private final String key;

	MemberInfoField(String key) {
		this.key = key;
	}

	public String key() {
		return key;
	}

}
