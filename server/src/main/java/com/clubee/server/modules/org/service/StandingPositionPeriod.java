package com.clubee.server.modules.org.service;

import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.api.TermView;
import java.time.LocalDate;

final class StandingPositionPeriod {
	private StandingPositionPeriod() {
	}

	static boolean consistent(PositionAssignment position, TermView term) {
		return position.getRole().isStanding() && position.getTermId() != null
			&& position.getClubId().equals(term.clubId()) && position.getTermId().equals(term.id())
			&& term.startOn().isBefore(term.endOn()) && position.getEndOn() != null
			&& !position.getStartOn().isBefore(term.startOn())
			&& !position.getEndOn().isBefore(position.getStartOn())
			&& !position.getEndOn().isAfter(term.endOn())
			&& (position.getRevokedAt() == null ? position.getRevokedOn() == null
				: position.getRevokedOn() != null
					&& !position.getRevokedOn().isBefore(position.getStartOn().minusDays(1))
					&& !position.getRevokedOn().isAfter(position.getEndOn()));
	}

	static boolean effective(PositionAssignment position, TermView term, LocalDate day) {
		if (!consistent(position, term) || !TermStatus.CURRENT.contains(term.status())
				|| day.isBefore(term.startOn()) || day.isBefore(position.getStartOn())) {
			return false;
		}
		if (position.getRevokedOn() != null) {
			return !day.isAfter(position.getRevokedOn());
		}
		return !day.isAfter(position.getEndOn()) || position.getEndOn().equals(term.endOn());
	}
}
