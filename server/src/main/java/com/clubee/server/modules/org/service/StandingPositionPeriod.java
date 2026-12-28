package com.clubee.server.modules.org.service;

import com.clubee.server.common.exception.ErrorCode;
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

	static boolean open(PositionAssignment position, TermView term, LocalDate today) {
		if (term != null && term.status() == TermStatus.CLOSED) {
			return false;
		}
		LocalDate last = lastDayOf(position);
		boolean untilHandover = position.getRevokedOn() == null && term != null && term.endOn().equals(last);
		return last == null || untilHandover || !last.isBefore(today) && !last.isBefore(position.getStartOn());
	}

	static LocalDate lastDayBefore(PositionAssignment position, LocalDate handoverOn) {
		LocalDate lastDay = handoverOn.minusDays(1);
		if (lastDay.isBefore(position.getStartOn())) {
			return position.getStartOn().minusDays(1);
		}
		return lastDay.isAfter(position.getEndOn()) ? position.getEndOn() : lastDay;
	}

	static boolean cancelled(PositionAssignment position) {
		LocalDate last = lastDayOf(position);
		return last != null && last.isBefore(position.getStartOn());
	}

	static ErrorCode assignmentBlock(TermView term, LocalDate today) {
		if (term == null) {
			return ErrorCode.NO_RUNNING_TERM;
		}
		if (term.status() == TermStatus.HANDING_OVER) {
			return ErrorCode.HANDOVER_IN_PROGRESS;
		}
		if (today.isAfter(term.endOn())) {
			return ErrorCode.TERM_OVERDUE;
		}
		return term.status() != TermStatus.RUNNING || today.isBefore(term.startOn()) ? ErrorCode.NO_RUNNING_TERM : null;
	}

	static boolean assignable(TermView term, LocalDate today) {
		return term.status() == TermStatus.RUNNING && !today.isAfter(term.endOn());
	}

	private static LocalDate lastDayOf(PositionAssignment position) {
		return position.getRevokedOn() == null ? position.getEndOn() : position.getRevokedOn();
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
