package com.clubee.server.modules.attendance.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.FieldErrors;
import com.clubee.server.common.export.ExportDocument;
import com.clubee.server.common.export.ExportFormat;
import com.clubee.server.common.export.ExportLayout;
import com.clubee.server.common.export.ExportSheet;
import com.clubee.server.common.export.ExportedFile;
import com.clubee.server.common.export.ReportExporter;
import com.clubee.server.common.text.DateText;
import com.clubee.server.common.text.SearchText;
import com.clubee.server.modules.attendance.dto.AttendancePersonRef;
import com.clubee.server.modules.attendance.dto.AttendanceSheetResponse;
import com.clubee.server.modules.attendance.entity.EventGuestCheckIn;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.repository.EventGuestCheckInRepository;
import com.clubee.server.modules.audit.api.AuditObjectType;
import com.clubee.server.modules.audit.api.AuditRecord;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.event.api.EventAttendanceInfo;
import com.clubee.server.modules.event.api.EventAttendanceQuery;
import com.clubee.server.modules.org.api.Permission;
import java.text.Collator;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AttendanceExportService {

	private static final String EXPORT_ATTENDANCE = "EXPORT_ATTENDANCE";

	private static final List<String> COLUMNS = List.of(
		"STT", "Họ tên", "Ban", "Trạng thái", "Thời điểm ghi nhận", "Phương thức", "Ghi chú");

	private static final ExportLayout LAYOUT = new ExportLayout(List.of(6), List.of());

	private final SessionAttendanceService sessionAttendance;

	private final EventAttendanceService eventAttendance;

	private final EventAttendanceQuery eventQuery;

	private final EventGuestCheckInRepository guestCheckInRepository;

	private final ClubQuery clubQuery;

	private final SessionGuard guard;

	private final AuditTrail auditTrail;

	private final ReportExporter exporter;

	private final Clock clock;

	@Transactional
	public ExportedFile exportSession(UUID clubId, UUID sessionId, UUID accountId, String format, String status) {
		Session session = sessionAttendance.requireSheetSession(clubId, sessionId, accountId);
		if (!guard.viewerOf(clubId, accountId).holds(Permission.ATT_08, session)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.attendance.forbidden.sessionExport");
		}
		Choice choice = Choice.of(format, status);
		AttendanceSheetResponse sheet = sessionAttendance.fullSheet(session, accountId);
		List<String> heading = List.of(
			clubLine(clubId),
			"Thời gian: " + DateText.range(session.getStartAt(), session.getEndAt()),
			"Địa điểm: " + session.getLocation());
		return write(clubId, accountId, sheet, heading, List.of(), choice);
	}

	@Transactional
	public ExportedFile exportEvent(
			UUID clubId, UUID eventId, UUID accountId, String rawDay, String format, String status) {
		EventAttendanceInfo event = eventAttendance.requireEventForOrganizer(clubId, eventId, accountId);
		if (!eventQuery.canExport(clubId, eventId, accountId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.attendance.forbidden.eventExport");
		}
		Choice choice = Choice.of(format, status);
		AttendanceSheetResponse sheet = eventAttendance.fullSheet(event, accountId, rawDay);
		LocalDate day = LocalDate.parse(sheet.day());
		List<String> heading = new ArrayList<>();
		heading.add(clubLine(clubId));
		heading.add("Thời gian sự kiện: " + DateText.range(event.startAt(), event.endAt()));
		if (sheet.days().size() > 1) {
			heading.add("Ngày điểm danh: " + DateText.date(day)
				+ " (ngày " + (sheet.days().indexOf(sheet.day()) + 1) + "/" + sheet.days().size() + ")");
		}
		heading.add("Địa điểm: "
			+ (event.location() == null || event.location().isBlank() ? "Chưa có" : event.location()));
		return write(clubId, accountId, sheet, heading, guestRows(eventId, day, sheet.closedAt() != null), choice);
	}

	private List<AttendanceExportRow> guestRows(UUID eventId, LocalDate day, boolean closed) {
		Map<UUID, Instant> checkIns = guestCheckInRepository.findByEventIdAndDayDate(eventId, day).stream()
			.collect(Collectors.toMap(EventGuestCheckIn::getRegistrationId, EventGuestCheckIn::getCheckedInAt));
		return eventQuery.listGuestRegistrations(eventId).stream()
			.filter(guest -> guest.holdsSeat() || checkIns.containsKey(guest.registrationId()))
			.map(guest -> AttendanceExportRow.ofGuest(guest, checkIns.get(guest.registrationId()), closed))
			.sorted(Comparator.comparing(AttendanceExportRow::fullName, Collator.getInstance(Locale.of("vi"))))
			.toList();
	}

	private ExportedFile write(
			UUID clubId,
			UUID accountId,
			AttendanceSheetResponse sheet,
			List<String> heading,
			List<AttendanceExportRow> guests,
			Choice choice) {
		List<AttendanceExportRow> rows = Stream.concat(
				sheet.rows().content().stream().map(AttendanceExportRow::ofMember), guests.stream())
			.filter(choice.filter()::keeps)
			.toList();
		String name = sheet.activity().name();
		LocalDate day = sheet.day() == null ? null : LocalDate.parse(sheet.day());
		List<String> details = new ArrayList<>(heading);
		details.add("Lọc: " + choice.filter().label() + " (" + rows.size() + " người)");
		details.add("Người xuất: " + nameOf(accountId) + ", lúc " + DateText.dateTime(Instant.now(clock)));
		ExportDocument document = new ExportDocument(
			"Danh sách điểm danh: " + name,
			subtitleOf(sheet),
			details,
			"diem-danh-" + SearchText.slug(name) + (day == null ? "" : "-ngay-" + day) + choice.filter().fileSuffix(),
			List.of(new ExportSheet(
				day == null ? "Điểm danh" : "Ngày " + DateText.date(day).replace('/', '-'),
				COLUMNS,
				IntStream.range(0, rows.size()).mapToObj(index -> rows.get(index).cells(index + 1)).toList(),
				LAYOUT)));
		ExportedFile file = exporter.export(document, choice.format(), LocalDate.now(clock));

		Map<String, Object> after = new LinkedHashMap<>();
		after.put("format", choice.format().name());
		after.put("filters", choice.filter().label());
		after.put("rows", rows.size());
		after.put("studentIds", false);
		auditTrail.record(new AuditRecord(clubId, accountId, EXPORT_ATTENDANCE, AuditObjectType.ATTENDANCE,
			sheet.activity().id().toString(),
			"Điểm danh " + name + (day == null ? "" : " ngày " + DateText.date(day)), null, after, null));
		return file;
	}

	private String clubLine(UUID clubId) {
		return "CLB: " + clubQuery.find(clubId).map(ClubSnapshot::name).orElse("");
	}

	private String nameOf(UUID accountId) {
		AttendancePersonRef person = guard.personRefsOf(Set.of(accountId)).get(accountId);
		return person == null ? "" : person.fullName();
	}

	private static String subtitleOf(AttendanceSheetResponse sheet) {
		if (sheet.closedAt() == null) {
			return "CHƯA CHỐT: danh sách có thể còn thay đổi.";
		}
		return "Đã chốt lúc " + DateText.dateTime(sheet.closedAt())
			+ (sheet.closedBy() == null ? "" : " bởi " + sheet.closedBy().fullName());
	}

	private record Choice(ExportFormat format, AttendanceExportFilter filter) {

		static Choice of(String format, String status) {
			Optional<ExportFormat> exportFormat = ExportFormat.parse(format);
			Optional<AttendanceExportFilter> filter = AttendanceExportFilter.parse(status);
			new FieldErrors()
				.addIf(exportFormat.isEmpty(), "format", "validation.export.format")
				.addIf(filter.isEmpty(), "status", "validation.attendance.exportFilter")
				.throwIfAny();
			return new Choice(exportFormat.orElseThrow(), filter.orElseThrow());
		}

	}

}
