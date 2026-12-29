package com.clubee.server.modules.club.dto;

import com.clubee.server.modules.club.api.OpenActivity;
import com.clubee.server.modules.club.api.OpenActivityType;
import com.clubee.server.modules.club.api.OpenEvent;
import com.clubee.server.modules.club.api.OpenRecruitment;
import com.clubee.server.modules.club.entity.Club;
import java.time.Instant;
import java.util.List;

public sealed interface OpenActivityResponse {

	record Event(
			String type,
			String id,
			String clubId,
			String clubName,
			String clubField,
			String name,
			Instant startAt,
			Instant endAt,
			String format,
			String location,
			Integer seatsLeft,
			Instant registrationDeadline) implements OpenActivityResponse {
	}

	record Recruitment(
			String type,
			String id,
			String clubId,
			String clubName,
			String clubField,
			String name,
			Instant closesAt,
			List<String> departments) implements OpenActivityResponse {

		public Recruitment {
			departments = List.copyOf(departments);
		}

	}

	static OpenActivityResponse from(Club club, OpenActivity activity) {
		return switch (activity) {
			case OpenEvent event -> new Event(OpenActivityType.EVENT.name(), event.id().toString(),
				club.getId().toString(), club.getName(), club.getField(), event.name(), event.startAt(), event.endAt(),
				event.format(), Texts.trimToNull(event.location()), event.seatsLeft(), event.registrationDeadline());
			case OpenRecruitment recruitment -> new Recruitment(OpenActivityType.RECRUITMENT.name(),
				recruitment.id().toString(), club.getId().toString(), club.getName(), club.getField(),
				recruitment.name(), recruitment.closesAt(),
				recruitment.departments().stream().map(OpenRecruitment.Department::name).toList());
		};
	}

}
