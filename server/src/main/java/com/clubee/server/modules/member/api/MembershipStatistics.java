package com.clubee.server.modules.member.api;

import java.time.LocalDate;
import java.util.UUID;

public interface MembershipStatistics {

	MembershipCounts countsOf(UUID clubId, LocalDate from, LocalDate to);

}
