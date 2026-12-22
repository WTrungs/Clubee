package com.clubee.server.modules.event.dto;

public record GuestRegistrationRequest(String fullName, String email, String phone) {

	public GuestRegistrationRequest {
		fullName = fullName == null ? "" : fullName.strip();
		email = email == null || email.isBlank() ? null : email.strip().toLowerCase();
		phone = phone == null || phone.isBlank() ? null : phone.strip();
	}

}
