package com.clubee.server.modules.roster.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class DepartmentTransferRowsTest {

	private final JsonMapper json = JsonMapper.builder().build();

	@Test
	void readsRowsInOrder() {
		assertThat(DepartmentTransferService
			.rowsOf(parse("[{\"membershipId\": \"a\", \"version\": 1}, {\"membershipId\": \"b\", \"version\": 0}]")))
			.containsExactly(new DepartmentTransferService.Row("a", 1), new DepartmentTransferService.Row("b", 0));
	}

	@Test
	void missingListIsEmpty() {
		assertThat(DepartmentTransferService.rowsOf(null)).isEmpty();
		assertThat(DepartmentTransferService.rowsOf(parse("null"))).isEmpty();
		assertThat(DepartmentTransferService.rowsOf(parse("{}"))).isEmpty();
	}

	@Test
	void pointsAtEveryMalformedRow() {
		JsonNode rows = parse("""
			[{"membershipId": "a", "version": 1}, {"membershipId": "b"}, null, {"membershipId": 3, "version": 1},
			{"membershipId": "c", "version": "1"}, {"membershipId": "d", "version": 1.5}]
			""");

		assertThatThrownBy(() -> DepartmentTransferService.rowsOf(rows)).isInstanceOfSatisfying(BusinessException.class,
			error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
				assertThat(error.getErrors()).extracting(detail -> detail.field())
					.containsExactly("members[1]", "members[2]", "members[3]", "members[4]", "members[5]");
			});
	}

	@Test
	void hugeVersionsAreMalformedInsteadOfWrappingAround() {
		assertThatThrownBy(() -> DepartmentTransferService
			.rowsOf(parse("[{\"membershipId\": \"a\", \"version\": 99999999999999999999}]")))
			.isInstanceOf(BusinessException.class);
	}

	private JsonNode parse(String value) {
		return json.readTree(value);
	}

}
