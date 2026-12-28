package com.clubee.server.modules.audit.service;

import com.clubee.server.common.text.MoneyText;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.audit.api.AuditObjectType;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import tools.jackson.databind.json.JsonMapper;

final class AuditLabels {

	static final Set<String> PERSON_FIELDS = Set.of("eventLead");

	private static final Set<String> HIDDEN_FIELDS = Set.of("positionIds");

	private static final String NO_END = "9999-12-31";

	private static final String EMPTY = "—";

	private static final Pattern DATE = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");

	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private static final Map<AuditObjectType, String> OBJECT_TYPES = new EnumMap<>(Map.ofEntries(
		Map.entry(AuditObjectType.MEMBERSHIP, "Tư cách thành viên"), Map.entry(AuditObjectType.POSITION, "Chức vụ"),
		Map.entry(AuditObjectType.PERMISSION, "Phân quyền"), Map.entry(AuditObjectType.ROLE, "Role"),
		Map.entry(AuditObjectType.PERMISSION_GROUP, "Nhóm quyền"),
		Map.entry(AuditObjectType.TRANSACTION, "Giao dịch quỹ"), Map.entry(AuditObjectType.ATTENDANCE, "Điểm danh"),
		Map.entry(AuditObjectType.TERM, "Nhiệm kỳ"), Map.entry(AuditObjectType.HANDOVER_ITEM, "Mục bàn giao"),
		Map.entry(AuditObjectType.CLUB, "Thông tin CLB"), Map.entry(AuditObjectType.ACCOUNT, "Tài khoản"),
		Map.entry(AuditObjectType.CONTRIBUTION, "Điểm đóng góp"),
		Map.entry(AuditObjectType.RECRUITMENT, "Đợt tuyển")));

	private static final Map<String, String> ACTIONS = Map.ofEntries(Map.entry("GRANT_POSITION", "Gán chức vụ"),
		Map.entry("END_POSITION", "Kết thúc chức vụ"), Map.entry("CHANGE_MEMBER_STATUS", "Đổi trạng thái thành viên"),
		Map.entry("TRANSFER_DEPARTMENT", "Chuyển ban"), Map.entry("UPDATE_MEMBER_INFO", "Sửa thông tin thành viên"),
		Map.entry("CREATE_TRANSACTION", "Tạo giao dịch"),
		Map.entry("CHANGE_TRANSACTION_STATUS", "Đổi trạng thái giao dịch"),
		Map.entry("CHANGE_PERMISSION", "Đổi quyền"), Map.entry("RESET_PERMISSION", "Đặt lại quyền mặc định"),
		Map.entry("CREATE_ROLE", "Tạo role"), Map.entry("UPDATE_ROLE", "Sửa role"),
		Map.entry("ARCHIVE_ROLE", "Xóa role"), Map.entry("RESTORE_ROLE_TEMPLATE", "Khôi phục role mẫu"),
		Map.entry("CREATE_PERMISSION_GROUP", "Tạo nhóm quyền"), Map.entry("UPDATE_PERMISSION_GROUP", "Sửa nhóm quyền"),
		Map.entry("ARCHIVE_PERMISSION_GROUP", "Xóa nhóm quyền"),
		Map.entry("ATTENDANCE_EDIT", "Sửa điểm danh sau khi chốt"), Map.entry("TERM_EXTEND", "Gia hạn nhiệm kỳ"),
		Map.entry("HANDOVER_START", "Bắt đầu bàn giao"), Map.entry("HANDOVER_APPOINTMENTS", "Ghi kết quả bầu"),
		Map.entry("HANDOVER_SUBSTITUTE_CONFIRM", "Xác nhận thay mục bàn giao"),
		Map.entry("LOCK_ACCOUNT", "Khóa tài khoản"), Map.entry("UNLOCK_ACCOUNT", "Mở khóa tài khoản"),
		Map.entry("SEND_PASSWORD_RESET", "Gửi đặt lại mật khẩu"),
		Map.entry("VIEW_ACCOUNT", "Xem thông tin tài khoản"), Map.entry("CHANGE_CLUB_STATUS", "Đổi trạng thái CLB"),
		Map.entry("EXPORT_MEMBERS", "Xuất danh sách thành viên"), Map.entry("EXPORT_REPORT", "Xuất báo cáo"),
		Map.entry("EXPORT_ATTENDANCE", "Xuất danh sách điểm danh"),
		Map.entry("ADJUST_CONTRIBUTION", "Điều chỉnh điểm đóng góp"),
		Map.entry("CREATE_RECRUITMENT", "Mở đợt tuyển"), Map.entry("UPDATE_RECRUITMENT", "Sửa đợt tuyển"),
		Map.entry("CLOSE_RECRUITMENT", "Đóng đợt tuyển"),
		Map.entry("EARLY_CLOSE_RECRUITMENT", "Đóng sớm đợt tuyển"),
		Map.entry("FINALIZE_RECRUITMENT", "Chốt kết quả tuyển"), Map.entry("CALL_RESERVE", "Gọi người dự bị"));

	private static final Map<String, String> FIELDS = Map.ofEntries(Map.entry("status", "Trạng thái"),
		Map.entry("startOn", "Từ ngày"), Map.entry("endOn", "Đến ngày"), Map.entry("enabled", "Được phép"),
		Map.entry("amount", "Số tiền"), Map.entry("eventLead", "Trưởng BTC giữ lại"),
		Map.entry("movedPositions", "Số chức vụ được dời"), Map.entry("rows", "Số dòng"),
		Map.entry("filters", "Bộ lọc"), Map.entry("report", "Báo cáo"), Map.entry("format", "Định dạng"),
		Map.entry("studentIds", "Có cột MSSV"), Map.entry("department", "Ban"),
		Map.entry("displayTitle", "Chức danh hiển thị"), Map.entry("internalNote", "Ghi chú nội bộ"),
		Map.entry("joinedOn", "Ngày gia nhập"), Map.entry("closedAt", "Thời điểm đóng"),
		Map.entry("finalizedAt", "Thời điểm chốt"), Map.entry("admitted", "Số người trúng tuyển"),
		Map.entry("reserve", "Số người dự bị"), Map.entry("notAdmitted", "Số người trượt"),
		Map.entry("responseDays", "Số ngày nhận kết quả"), Map.entry("name", "Tên"),
		Map.entry("description", "Mô tả"), Map.entry("opensAt", "Giờ mở nhận đơn"),
		Map.entry("closesAt", "Giờ đóng nhận đơn"), Map.entry("quotas", "Chỉ tiêu"),
		Map.entry("rounds", "Vòng tuyển"), Map.entry("questions", "Câu hỏi"),
		Map.entry("criteria", "Tiêu chí chấm"), Map.entry("judges", "Giám khảo"));

	private static final Map<AuditObjectType, Map<String, String>> STATUSES = new EnumMap<>(Map.of(
		AuditObjectType.MEMBERSHIP, Map.of("PENDING", "Chờ duyệt", "PROBATION", "Thử việc", "ACTIVE", "Chính thức",
			"ON_LEAVE", "Tạm nghỉ", "LEFT", "Đã rời"),
		AuditObjectType.TRANSACTION, Map.of("PROPOSED", "Chờ duyệt", "APPROVED", "Đã duyệt, chờ ghi sổ", "POSTED",
			"Đã ghi sổ", "REJECTED", "Bị từ chối", "WITHDRAWN", "Đã rút", "CANCELLED", "Đã hủy"),
		AuditObjectType.ATTENDANCE, Map.of("PRESENT", "Có mặt", "LATE", "Đi muộn", "EXCUSED", "Vắng có phép",
			"ABSENT", "Vắng không phép"),
		AuditObjectType.HANDOVER_ITEM, Map.of("PENDING", "Chờ xác nhận", "CONFIRMED", "Đã xác nhận", "RESOLVED",
			"Không cần bàn giao"),
		AuditObjectType.CLUB, Map.of("ACTIVE", "Hoạt động", "SUSPENDED", "Tạm ngừng", "DISSOLVED", "Đã giải thể")));

	private AuditLabels() {
	}

	static String action(String action) {
		return ACTIONS.getOrDefault(action, action);
	}

	static String objectType(AuditObjectType type) {
		return OBJECT_TYPES.get(type);
	}

	static String changes(AuditObjectType type, Map<String, Object> names, Map<String, Object> before,
		Map<String, Object> after) {
		Set<String> fields = new LinkedHashSet<>();
		if (before != null) {
			fields.addAll(before.keySet());
		}
		if (after != null) {
			fields.addAll(after.keySet());
		}
		String joined = fields.stream()
			.filter(field -> !HIDDEN_FIELDS.contains(field))
			.map(field -> FIELDS.getOrDefault(field, field) + ": "
				+ value(type, names, field, before == null ? null : before.get(field)) + " → "
				+ value(type, names, field, after == null ? null : after.get(field)))
			.collect(Collectors.joining("; "));
		return joined.isEmpty() ? null : joined;
	}

	static String value(AuditObjectType type, Map<String, Object> names, String field, Object value) {
		if (value == null) {
			return EMPTY;
		}
		if (value instanceof Collection<?> items) {
			return items.isEmpty() ? EMPTY
				: items.stream().map(item -> value(type, names, field, item)).collect(Collectors.joining(", "));
		}
		if (value instanceof Boolean flag) {
			return flag ? "Có" : "Không";
		}
		if (PERSON_FIELDS.contains(field) && value instanceof String id) {
			Object name = names == null ? null : names.get(id);
			return name == null ? id : name.toString();
		}
		if ("status".equals(field) && value instanceof String status) {
			return STATUSES.getOrDefault(type, Map.of()).getOrDefault(status, status);
		}
		if ("amount".equals(field) && value instanceof Number amount) {
			return MoneyText.format(amount.longValue());
		}
		if (value instanceof String text && DATE.matcher(text).matches()) {
			return NO_END.equals(text) ? "Không thời hạn" : day(text);
		}
		if (value instanceof String text) {
			return text;
		}
		if (value instanceof Number number) {
			return number(number);
		}
		return MAPPER.writeValueAsString(value);
	}

	static List<UUID> personIds(Map<String, Object> before, Map<String, Object> after) {
		Set<UUID> ids = new LinkedHashSet<>();
		for (Map<String, Object> values : Arrays.asList(before, after)) {
			if (values == null) {
				continue;
			}
			for (String field : PERSON_FIELDS) {
				Object raw = values.get(field);
				List<Object> items = raw instanceof Collection<?> collection ? new ArrayList<>(collection)
					: Collections.singletonList(raw);
				items.stream()
					.filter(String.class::isInstance)
					.map(item -> QueryParams.uuid((String) item))
					.forEach(id -> id.ifPresent(ids::add));
			}
		}
		return List.copyOf(ids);
	}

	private static String day(String text) {
		try {
			return LocalDate.parse(text).format(DAY);
		}
		catch (DateTimeParseException ex) {
			return text;
		}
	}

	private static String number(Number number) {
		double value = number.doubleValue();
		if ((number instanceof Double || number instanceof Float) && value == Math.rint(value)
			&& !Double.isInfinite(value)) {
			return Long.toString((long) value);
		}
		return number.toString();
	}

}
