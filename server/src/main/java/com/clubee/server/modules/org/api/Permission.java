package com.clubee.server.modules.org.api;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

public enum Permission {

	CLB_01("CLB-01", Action.EDIT, "Sửa hồ sơ, logo, ảnh bìa CLB", "C"),
	CLB_02("CLB-02", Action.EDIT, "Sửa tham số CLB", "C"),
	CLB_03("CLB-03", Action.EDIT, "Đổi trạng thái CLB", "C"),
	CLB_04("CLB-04", Action.VIEW, "Xem tin nháp, tin đã ẩn", "C"),
	CLB_05("CLB-05", Action.CREATE, "Viết tin tức", "C", "CLB-04"),
	CLB_06("CLB-06", Action.EDIT, "Sửa tin tức", "C", "CLB-04"),
	CLB_07("CLB-07", Action.APPROVE, "Xuất bản, ẩn tin tức", "C", "CLB-04"),
	MEM_01("MEM-01", Action.VIEW, "Xem MSSV", "CDE"),
	MEM_02("MEM-02", Action.CREATE, "Tạo, thu hồi lời mời gia nhập", "C"),
	MEM_03("MEM-03", Action.APPROVE, "Duyệt yêu cầu gia nhập", "C"),
	MEM_04("MEM-04", Action.VIEW, "Xem SĐT, email", "CD"),
	MEM_05("MEM-05", Action.APPROVE, "Duyệt xin tạm nghỉ", "C"),
	MEM_06("MEM-06", Action.EDIT, "Sửa thông tin thành viên", "C", "MEM-11"),
	MEM_07("MEM-07", Action.EDIT, "Đổi trạng thái thành viên", "C"),
	MEM_08("MEM-08", Action.DELETE, "Đưa thành viên ra khỏi CLB", "C", "MEM-07"),
	MEM_09("MEM-09", Action.EDIT, "Xử lý tồn đọng", "C"),
	MEM_10("MEM-10", Action.EDIT, "Chuyển ban chính", "C"),
	MEM_11("MEM-11", Action.VIEW, "Xem ghi chú nội bộ, lịch sử thành viên", "C"),
	MEM_12("MEM-12", Action.VIEW, "Xuất danh sách thành viên", "C", "MEM-04"),
	ORG_01("ORG-01", Action.CREATE, "Tạo, sửa ban chuyên môn", "C"),
	ORG_02("ORG-02", Action.DELETE, "Đóng ban chuyên môn", "C"),
	ORG_03("ORG-03", Action.VIEW, "Xem lịch sử thay đổi nhân sự", "C"),
	ORG_04("ORG-04", Action.VIEW, "Xem role, nhóm quyền", "C"),
	ORG_05("ORG-05", Action.CREATE, "Tạo role", "C", "ORG-04"),
	ORG_06("ORG-06", Action.EDIT, "Sửa role", "C", "ORG-04"),
	ORG_07("ORG-07", Action.DELETE, "Xóa role", "C", "ORG-04"),
	ORG_08("ORG-08", Action.CREATE, "Tạo nhóm quyền", "C", "ORG-04"),
	ORG_09("ORG-09", Action.EDIT, "Sửa nhóm quyền", "C", "ORG-04"),
	ORG_10("ORG-10", Action.DELETE, "Xóa nhóm quyền", "C", "ORG-04"),
	ORG_11("ORG-11", Action.CREATE, "Gán chức vụ", "C"),
	ORG_12("ORG-12", Action.DELETE, "Thu hồi chức vụ", "C"),
	TERM_01("TERM-01", Action.CREATE, "Khai báo nhiệm kỳ mới", "C"),
	TERM_02("TERM-02", Action.EDIT, "Gia hạn nhiệm kỳ", "C"),
	TERM_03("TERM-03", Action.CREATE, "Bắt đầu bàn giao, ghi kết quả bầu", "C"),
	TERM_04("TERM-04", Action.APPROVE, "Xác nhận mục bàn giao", "C"),
	TERM_05("TERM-05", Action.APPROVE, "Hoàn tất bàn giao", "C", "TERM-04"),
	TERM_06("TERM-06", Action.APPROVE, "Hoàn tất thay người không bàn giao", "C", "TERM-04"),
	REC_01("REC-01", Action.VIEW, "Xem đợt tuyển, đơn ứng tuyển", "CR"),
	REC_02("REC-02", Action.CREATE, "Tạo đợt tuyển", "C", "REC-01"),
	REC_03("REC-03", Action.EDIT, "Sửa, đóng đợt tuyển", "C", "REC-01"),
	REC_04("REC-04", Action.APPROVE, "Xét đơn theo vòng", "C", "REC-01"),
	REC_05("REC-05", Action.EDIT, "Quản lý ca phỏng vấn", "C", "REC-01"),
	REC_06("REC-06", Action.EDIT, "Phân công giám khảo", "C", "REC-01"),
	REC_07("REC-07", Action.APPROVE, "Chốt kết quả tuyển", "C", "REC-04"),
	REC_08("REC-08", Action.APPROVE, "Gọi người dự bị", "C", "REC-07"),
	ATT_01("ATT-01", Action.CREATE, "Tạo buổi sinh hoạt", "CD"),
	ATT_02("ATT-02", Action.EDIT, "Sửa, hủy buổi sinh hoạt", "CD"),
	ATT_03("ATT-03", Action.APPROVE, "Duyệt xin phép vắng", "CD"),
	ATT_04("ATT-04", Action.CREATE, "Mở điểm danh bằng QR", "CD"),
	ATT_05("ATT-05", Action.EDIT, "Điểm danh thủ công", "CD"),
	ATT_06("ATT-06", Action.APPROVE, "Chốt điểm danh", "CD"),
	ATT_07("ATT-07", Action.EDIT, "Sửa điểm danh sau khi chốt", "CD", "ATT-06"),
	ATT_08("ATT-08", Action.VIEW, "Xuất danh sách điểm danh", "CDE"),
	EVT_01("EVT-01", Action.CREATE, "Tạo sự kiện", "C"),
	EVT_02("EVT-02", Action.EDIT, "Sửa thông tin sự kiện", "CE"),
	EVT_03("EVT-03", Action.DELETE, "Hủy sự kiện", "C"),
	EVT_04("EVT-04", Action.EDIT, "Mở đăng ký, dời thời gian sự kiện", "CE"),
	EVT_05("EVT-05", Action.APPROVE, "Duyệt đề xuất sự kiện", "C"),
	EVT_06("EVT-06", Action.CREATE, "Lập tiểu ban", "CE"),
	EVT_07("EVT-07", Action.CREATE, "Mời nhân sự vào ban tổ chức", "CES"),
	EVT_08("EVT-08", Action.CREATE, "Thêm cộng tác viên", "CE"),
	EVT_09("EVT-09", Action.APPROVE, "Đóng sự kiện", "CE"),
	EVT_10("EVT-10", Action.EDIT, "Điểm danh sự kiện, khách mời", "CE"),
	EVT_11("EVT-11", Action.APPROVE, "Duyệt tự đăng ký vượt chỉ tiêu", "CE"),
	EVT_12("EVT-12", Action.CREATE, "Mời CLB đồng tổ chức", "CE"),
	EVT_13("EVT-13", Action.APPROVE, "Trả lời lời mời đồng tổ chức", "C"),
	TASK_01("TASK-01", Action.CREATE, "Giao việc", "CDES"),
	TASK_02("TASK-02", Action.EDIT, "Đổi người, hạn, việc tiền đề", "CDES", "TASK-01"),
	TASK_03("TASK-03", Action.DELETE, "Hủy việc", "CDES", "TASK-01"),
	TASK_04("TASK-04", Action.DELETE, "Ẩn bình luận của người khác", "CDES"),
	TASK_05("TASK-05", Action.VIEW, "Xem mọi việc trong phạm vi", "CDES"),
	TASK_06("TASK-06", Action.VIEW, "Xem khối lượng việc theo người", "CDES", "TASK-05"),
	TASK_07("TASK-07", Action.VIEW, "Xem timeline tiến độ", "CDES", "TASK-05"),
	FIN_01("FIN-01", Action.CREATE, "Đề xuất chi", "CDE"),
	FIN_02("FIN-02", Action.CREATE, "Ghi khoản thu", "C"),
	FIN_03("FIN-03", Action.EDIT, "Ghi sổ khoản chi", "C", "FIN-15"),
	FIN_04("FIN-04", Action.APPROVE, "Duyệt chi", "C", "FIN-15"),
	FIN_05("FIN-05", Action.CREATE, "Tạo giao dịch điều chỉnh", "C"),
	FIN_06("FIN-06", Action.APPROVE, "Duyệt điều chỉnh giảm quỹ", "C"),
	FIN_07("FIN-07", Action.CREATE, "Đề xuất tạm ứng", "CDE"),
	FIN_08("FIN-08", Action.APPROVE, "Duyệt tạm ứng", "C"),
	FIN_09("FIN-09", Action.EDIT, "Ghi đã ứng, quyết toán tạm ứng", "C"),
	FIN_10("FIN-10", Action.CREATE, "Mở đợt đóng quỹ", "C", "FIN-14"),
	FIN_11("FIN-11", Action.EDIT, "Xác nhận đã nộp quỹ", "C", "FIN-14"),
	FIN_12("FIN-12", Action.APPROVE, "Quyết toán quỹ sự kiện", "C"),
	FIN_13("FIN-13", Action.VIEW, "Xem báo cáo thu chi", "C"),
	FIN_14("FIN-14", Action.VIEW, "Xem các đợt đóng quỹ", "C"),
	FIN_15("FIN-15", Action.VIEW, "Xem khoản chi chưa ghi sổ", "CE"),
	AST_01("AST-01", Action.CREATE, "Thêm, sửa tài sản", "C"),
	AST_02("AST-02", Action.APPROVE, "Duyệt, giao lượt mượn", "C", "AST-05"),
	AST_03("AST-03", Action.EDIT, "Nhận trả tài sản", "C", "AST-05"),
	AST_04("AST-04", Action.EDIT, "Ghi, xử lý sự cố tài sản", "C"),
	AST_05("AST-05", Action.VIEW, "Xem mọi lượt mượn", "C"),
	DOC_01("DOC-01", Action.CREATE, "Tải lên tài liệu", "CDE"),
	DOC_02("DOC-02", Action.EDIT, "Tải phiên bản mới", "CDE"),
	DOC_03("DOC-03", Action.DELETE, "Ẩn tài liệu", "CDE"),
	DOC_04("DOC-04", Action.VIEW, "Xem, khôi phục tài liệu đã ẩn", "C"),
	NOT_01("NOT-01", Action.CREATE, "Gửi thông báo", "CDE"),
	NOT_02("NOT-02", Action.EDIT, "Ghim thông báo, xem ai đã đọc", "CDE", "NOT-01"),
	KPI_01("KPI-01", Action.EDIT, "Cấu hình quy tắc điểm", "C"),
	KPI_02("KPI-02", Action.EDIT, "Điều chỉnh điểm thủ công", "C", "KPI-03"),
	KPI_03("KPI-03", Action.VIEW, "Xem, xuất điểm toàn CLB", "C"),
	KPI_04("KPI-04", Action.EDIT, "Bật, tắt bảng xếp hạng", "C"),
	RPT_01("RPT-01", Action.VIEW, "Xem, xuất báo cáo CLB", "C"),
	RPT_02("RPT-02", Action.VIEW, "Xem báo cáo ban", "CD"),
	RPT_03("RPT-03", Action.VIEW, "Xem báo cáo sự kiện", "CE"),
	RPT_04("RPT-04", Action.VIEW, "Xem nhật ký thao tác", "C");

	public enum Action {
		VIEW, CREATE, EDIT, DELETE, APPROVE
	}

	private static final Map<String, Permission> BY_CODE = Arrays.stream(values())
		.collect(Collectors.toUnmodifiableMap(Permission::code, Function.identity()));

	private final String code;

	private final Action action;

	private final String label;

	private final Set<AccessScope.Kind> scopes;

	private final List<String> dependsOnCodes;

	Permission(String code, Action action, String label, String scopeLetters, String... dependsOn) {
		this.code = code;
		this.action = action;
		this.label = label;
		this.scopes = Collections.unmodifiableSet(scopesOf(scopeLetters));
		this.dependsOnCodes = List.of(dependsOn);
	}

	public String code() {
		return code;
	}

	public String module() {
		return code.substring(0, code.indexOf('-'));
	}

	public Action action() {
		return action;
	}

	public String label() {
		return label;
	}

	public Set<AccessScope.Kind> scopes() {
		return scopes;
	}

	public Set<Permission> dependsOn() {
		EnumSet<Permission> result = EnumSet.noneOf(Permission.class);
		dependsOnCodes.forEach(dependency -> result.add(BY_CODE.get(dependency)));
		return Collections.unmodifiableSet(result);
	}

	public static Optional<Permission> fromCode(String code) {
		return Optional.ofNullable(BY_CODE.get(code));
	}

	private static EnumSet<AccessScope.Kind> scopesOf(String letters) {
		EnumSet<AccessScope.Kind> kinds = EnumSet.noneOf(AccessScope.Kind.class);
		for (char letter : letters.toCharArray()) {
			kinds.add(switch (letter) {
				case 'C' -> AccessScope.Kind.CLUB;
				case 'D' -> AccessScope.Kind.DEPARTMENT;
				case 'E' -> AccessScope.Kind.EVENT;
				case 'S' -> AccessScope.Kind.SUBCOMMITTEE;
				case 'R' -> AccessScope.Kind.RECRUITMENT;
				default -> throw new IllegalArgumentException(letters);
			});
		}
		return kinds;
	}

}
