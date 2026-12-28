package com.clubee.server.modules.roster.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.modules.member.api.MemberStatus;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MemberTransitionTest {

	@ParameterizedTest
	@CsvSource({
		"PENDING, APPROVE_PROBATION APPROVE_ACTIVE REJECT",
		"PROBATION, CONFIRM REMOVE",
		"ACTIVE, PUT_ON_LEAVE REMOVE",
		"ON_LEAVE, RETURN REMOVE",
		"LEFT, ''"
	})
	void eachStatusHasItsOwnActions(MemberStatus status, String expected) {
		List<String> actions = Arrays.stream(MemberTransition.values())
			.filter(action -> action.startsFrom(status))
			.map(Enum::name)
			.toList();

		assertThat(String.join(" ", actions)).isEqualTo(expected);
	}

	@ParameterizedTest
	@CsvSource({
		"APPROVE_PROBATION, PROBATION, MEM-03", "APPROVE_ACTIVE, ACTIVE, MEM-03", "REJECT, LEFT, MEM-03",
		"CONFIRM, ACTIVE, MEM-07", "PUT_ON_LEAVE, ON_LEAVE, MEM-07", "RETURN, ACTIVE, MEM-07", "REMOVE, LEFT, MEM-08"
	})
	void eachActionHasATargetAndAPermission(MemberTransition action, MemberStatus to, String permission) {
		assertThat(action.to()).isEqualTo(to);
		assertThat(action.permission().code()).isEqualTo(permission);
	}

	@Test
	void unknownActionsAreNotParsed() {
		assertThat(MemberTransition.parse("REMOVE")).contains(MemberTransition.REMOVE);
		assertThat(MemberTransition.parse("remove")).isEmpty();
		assertThat(MemberTransition.parse(null)).isEmpty();
	}

}
