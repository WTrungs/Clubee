package com.clubee.server.modules.roster.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.export.ExportDocument;
import com.clubee.server.common.export.ExportFormat;
import com.clubee.server.common.export.ExportSheet;
import com.clubee.server.common.export.ExportedFile;
import com.clubee.server.common.export.ReportExporter;
import com.clubee.server.common.text.DateText;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.roster.dto.MemberContactResponse;
import com.clubee.server.modules.roster.dto.MemberFilter;
import com.clubee.server.modules.roster.dto.MemberSummaryResponse;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MemberExportService {

	private static final List<String> COLUMNS = List.of("Họ tên", "Trạng thái", "Ban", "Chức vụ", "Ngày vào", "Email",
		"Số điện thoại", "MSSV", "Khoa", "Lớp");

	private final RosterGate gate;

	private final MemberSearch search;

	private final ReportExporter exporter;

	private final MemberAudit audit;

	private final Clock clock;

	@Transactional
	public ExportedFile export(String clubId, UUID accountId, String format, MemberFilter filter) {
		RosterViewer viewer = gate.enter(clubId, accountId);
		RosterGate.require(viewer, Permission.MEM_12, "error.member.forbidden.export");
		if (!ExportFormat.XLSX.extension().equals(format)) {
			throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.member.validation.export")
				.withFieldError("format", "validation.member.export.format");
		}
		MemberSearch.Result found = search.find(viewer, filter);
		List<List<Object>> rows = found.members().stream()
			.map(member -> row(found.context().summary(member)))
			.toList();
		LocalDate today = LocalDate.now(clock);
		ExportedFile file = exporter.export(new ExportDocument("Danh sách thành viên " + viewer.club().name(),
			rows.size() + " người - xuất ngày " + DateText.date(today),
			"thanh-vien-" + viewer.club().shortName().toLowerCase(Locale.ROOT),
			List.of(new ExportSheet("Thành viên", COLUMNS, rows))), ExportFormat.XLSX, today);
		audit.exported(viewer, rows.size(), filterText(filter, found.context()));
		return file;
	}

	private static List<Object> row(MemberSummaryResponse member) {
		MemberContactResponse contact = member.contact();
		return Arrays.asList(member.person().fullName(), member.status().label(),
			member.department() == null ? null : member.department().name(),
			String.join(", ", member.positionTitles()), DateText.date(member.joinedOn()),
			contact == null ? null : contact.email(), contact == null ? null : contact.phone(), member.studentId(),
			member.facultyName(), member.className());
	}

	static String filterText(MemberFilter filter, MemberContext context) {
		List<String> parts = new ArrayList<>(Arrays.stream(MemberStatus.values())
			.filter(status -> status != MemberStatus.PENDING && filter.statuses().contains(status.name()))
			.map(MemberStatus::label)
			.toList());
		if (present(filter.departmentId())) {
			parts.add("ban " + context.departments().values().stream()
				.filter(department -> department.id().toString().equals(filter.departmentId()))
				.map(department -> department.name())
				.findFirst()
				.orElse("không xác định"));
		}
		if (MemberSearch.NO_ROLE.equals(filter.role())) {
			parts.add("không giữ chức vụ");
		}
		else if (MemberSearch.filtersByRole(filter.role())) {
			parts.add("chức vụ " + PositionRole.valueOf(filter.role()).title());
		}
		if (present(filter.joinYear())) {
			parts.add("vào năm " + filter.joinYear().strip());
		}
		if (present(filter.keyword())) {
			parts.add("từ khóa \"" + filter.keyword().strip() + "\"");
		}
		return parts.isEmpty() ? "Không lọc" : String.join(", ", parts);
	}

	private static boolean present(String value) {
		return value != null && !value.isBlank();
	}

}
