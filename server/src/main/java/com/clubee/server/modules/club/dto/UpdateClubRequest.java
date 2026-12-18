package com.clubee.server.modules.club.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateClubRequest(
		@NotNull(message = "{validation.club.name.size}")
		@Size(min = 3, max = 100, message = "{validation.club.name.size}")
		String name,

		@NotNull(message = "{validation.club.shortName.size}")
		@Size(min = 2, max = 10, message = "{validation.club.shortName.size}")
		String shortName,

		@NotNull(message = "{validation.club.field.size}")
		@Size(min = 2, max = 50, message = "{validation.club.field.size}")
		String field,

		@NotNull(message = "{validation.club.description.size}")
		@Size(min = 10, max = 1000, message = "{validation.club.description.size}")
		String description,

		@Email(regexp = "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$", message = "{validation.club.contactEmail.invalid}")
		@Size(max = 254, message = "{validation.club.contactEmail.invalid}")
		String contactEmail,

		@Pattern(regexp = "^0\\d{9,10}$", message = "{validation.club.contactPhone.invalid}")
		String contactPhone,

		@Size(max = 200, message = "{validation.club.contactUrl.size}")
		@Pattern(regexp = "^[Hh][Tt][Tt][Pp][Ss]?://[^\\s/$.?#][^\\s]*$",
			message = "{validation.club.contactUrl.invalid}")
		String contactUrl,

		@Size(max = 5000, message = "{validation.club.rules.size}")
		String rules,

		Boolean collectsStudentId,

		Long version) {

	public UpdateClubRequest {
		name = Texts.trim(name);
		shortName = Texts.trim(shortName);
		field = Texts.trim(field);
		description = Texts.trim(description);
		contactEmail = Texts.trimToNull(contactEmail);
		contactPhone = Texts.trimToNull(contactPhone == null ? null : contactPhone.replaceAll("[\\s.-]", ""));
		contactUrl = Texts.trimToNull(contactUrl);
		rules = Texts.trimToEmpty(rules);
		collectsStudentId = Boolean.TRUE.equals(collectsStudentId);
	}

}
