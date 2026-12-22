package com.clubee.server.modules.finance.dto;

import java.util.List;

public record OpenDuesRequest(String name, Long amount, String dueOn, List<Exemption> exemptions) {

	public record Exemption(String userId, String kind, Long amount, String reason) {
	}

}
