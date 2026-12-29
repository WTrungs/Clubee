package com.clubee.server.modules.audit.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.modules.audit.api.AuditObjectType;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuditLabelsTest {

	@Test
	void statusUsesLabelOfObjectTypeAndAmountIsMoney() {
		Map<String, Object> after = new LinkedHashMap<>();
		after.put("status", "PROPOSED");
		after.put("amount", 1_500_000);

		assertThat(AuditLabels.changes(AuditObjectType.TRANSACTION, Map.of(), null, after))
			.isEqualTo("Trạng thái: — → Chờ duyệt; Số tiền: — → 1.500.000 đ");
		assertThat(AuditLabels.changes(AuditObjectType.MEMBERSHIP, Map.of(), Map.of("status", "ACTIVE"),
			Map.of("status", "LEFT"))).isEqualTo("Trạng thái: Chính thức → Đã rời");
		assertThat(AuditLabels.changes(AuditObjectType.CONTRIBUTION, Map.of(), null, Map.of("status", "X")))
			.isEqualTo("Trạng thái: — → X");
	}

	@Test
	void exportFieldsKeepOrderOfAppearance() {
		Map<String, Object> after = new LinkedHashMap<>();
		after.put("report", "Báo cáo thu chi");
		after.put("format", "XLSX");
		after.put("rows", 12);

		assertThat(AuditLabels.changes(AuditObjectType.CLUB, Map.of(), null, after))
			.isEqualTo("Báo cáo: — → Báo cáo thu chi; Định dạng: — → XLSX; Số dòng: — → 12");
	}

	@Test
	void datesBooleansListsPeopleAndHiddenFields() {
		String leadId = UUID.randomUUID().toString();
		Map<String, Object> before = new LinkedHashMap<>();
		before.put("endOn", "2026-12-31");
		before.put("enabled", true);
		before.put("positionIds", List.of("p1"));
		Map<String, Object> after = new LinkedHashMap<>();
		after.put("endOn", "9999-12-31");
		after.put("enabled", false);
		after.put("eventLead", List.of(leadId));
		after.put("note", List.of());
		after.put("weight", 5.0);

		assertThat(AuditLabels.changes(AuditObjectType.TERM, Map.of(leadId, "Lê Trưởng"), before, after))
			.isEqualTo("Đến ngày: 31/12/2026 → Không thời hạn; Được phép: Có → Không; "
				+ "Trưởng BTC giữ lại: — → Lê Trưởng; note: — → —; weight: — → 5");
	}

	@Test
	void recruitmentFieldsHaveVietnameseLabels() {
		Map<String, Object> after = new LinkedHashMap<>();
		after.put("name", "Tuyển đợt 2");
		after.put("opensAt", "08:00 01/02/2027");
		after.put("closesAt", "22:00 15/02/2027");
		after.put("quotas", List.of("Chuyên môn (3 người)", "Hậu cần (2 người)"));
		after.put("judges", List.of("Lê Thu Hà"));

		assertThat(AuditLabels.changes(AuditObjectType.RECRUITMENT, Map.of(), null, after)).isEqualTo(
			"Tên: — → Tuyển đợt 2; Giờ mở nhận đơn: — → 08:00 01/02/2027; Giờ đóng nhận đơn: — → 22:00 15/02/2027; "
				+ "Chỉ tiêu: — → Chuyên môn (3 người), Hậu cần (2 người); Giám khảo: — → Lê Thu Hà");
	}

	@Test
	void earlyClosedRecruitmentIsReadable() {
		Map<String, Object> before = new LinkedHashMap<>();
		before.put("closedAt", null);

		assertThat(AuditLabels.action("EARLY_CLOSE_RECRUITMENT")).isEqualTo("Đóng sớm đợt tuyển");
		assertThat(AuditLabels.changes(AuditObjectType.RECRUITMENT, Map.of(), before, Map.of("closedAt", "10:00 28/12/2026")))
			.isEqualTo("Thời điểm đóng: — → 10:00 28/12/2026");
	}

	@Test
	void unknownActionKeepsCodeAndEmptyChangesAreNull() {
		assertThat(AuditLabels.action("EXPORT_REPORT")).isEqualTo("Xuất báo cáo");
		assertThat(AuditLabels.action("SOMETHING_NEW")).isEqualTo("SOMETHING_NEW");
		assertThat(AuditLabels.objectType(AuditObjectType.TRANSACTION)).isEqualTo("Giao dịch quỹ");
		assertThat(AuditLabels.changes(AuditObjectType.CLUB, Map.of(), null, null)).isNull();
		assertThat(AuditLabels.value(AuditObjectType.CLUB, Map.of(), "filters", Map.of("q", "an")))
			.isEqualTo("{\"q\":\"an\"}");
	}

	@Test
	void personIdsComeOnlyFromPersonFields() {
		UUID first = UUID.randomUUID();
		UUID second = UUID.randomUUID();

		assertThat(AuditLabels.personIds(Map.of("eventLead", first.toString(), "userId", UUID.randomUUID().toString()),
			Map.of("eventLead", List.of(first.toString(), second.toString(), "khong-phai-ma")))).containsExactly(first,
				second);
		assertThat(AuditLabels.personIds(null, null)).isEmpty();
	}

}
