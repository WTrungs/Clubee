package com.clubee.server.modules.contribution.service;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.FieldErrors;
import com.clubee.server.common.export.ExportDocument;
import com.clubee.server.common.export.ExportFormat;
import com.clubee.server.common.export.ExportSheet;
import com.clubee.server.common.export.ExportedFile;
import com.clubee.server.common.export.ReportExporter;
import com.clubee.server.common.text.SearchText;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.contribution.dto.PersonRefResponse;
import com.clubee.server.modules.contribution.dto.SourceTotalResponse;
import com.clubee.server.modules.contribution.entity.ContributionRecord;
import com.clubee.server.modules.contribution.entity.ContributionSource;
import com.clubee.server.modules.contribution.repository.ContributionRecordRepository;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.report.api.ReportPeriodApi;
import com.clubee.server.modules.report.api.ReportPeriodQuery;
import com.clubee.server.modules.report.api.ReportRange;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ContributionExportService {

	static final Map<ContributionSource, String> SOURCE_LABELS = new EnumMap<>(Map.of(ContributionSource.ATTENDANCE,
		"Điểm danh", ContributionSource.ATTENDANCE_EDIT, "Sửa điểm danh", ContributionSource.TASK, "Công việc",
		ContributionSource.EVENT_ROLE, "Vai trò BTC", ContributionSource.MANUAL, "Điều chỉnh thủ công"));

	static final String EXPORT_NAME = "Báo cáo điểm đóng góp";

	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	private static final DateTimeFormatter MOMENT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
		.withZone(ClockConfig.ZONE);

	private final ContributionGate gate;

	private final ContributionService contributionService;

	private final ContributionRecordRepository recordRepository;

	private final ContributionPeople people;

	private final ReportPeriodApi periodApi;

	private final ReportExporter exporter;

	private final AuditTrail auditTrail;

	private final Clock clock;

	@Transactional
	public ExportedFile export(UUID clubId, UUID accountId, String format, ReportPeriodQuery query) {
		ContributionViewer viewer = gate.enter(clubId, accountId);
		ContributionGate.require(viewer, Permission.KPI_03, "error.contribution.forbidden.export");
		Optional<ExportFormat> exportFormat = ExportFormat.parse(format);
		new FieldErrors().addIf(exportFormat.isEmpty(), "format", "validation.export.format").throwIfAny();
		ReportRange range = periodApi.resolve(clubId, query);
		String clubName = viewer.club().name();
		ExportSheet summary = summarySheet(clubId, range);
		ExportDocument document = new ExportDocument("Báo cáo điểm đóng góp - " + clubName,
			"Kỳ " + range.label() + " (" + range.from().format(DAY) + " – " + range.to().format(DAY) + ")",
			"diem-dong-gop-" + slugOr(clubName), List.of(summary, detailSheet(clubId, range)));
		ExportedFile file = exporter.export(document, exportFormat.orElseThrow(), LocalDate.now(clock));
		auditTrail.recordExport(accountId, clubId, EXPORT_NAME, exportFormat.orElseThrow(), summary.rows().size());
		return file;
	}

	private ExportSheet summarySheet(UUID clubId, ReportRange range) {
		List<String> columns = new ArrayList<>(List.of("Hạng", "Họ tên", "Ban", "Tổng"));
		for (ContributionSource source : ContributionSource.values()) {
			columns.add(SOURCE_LABELS.get(source));
		}
		List<List<Object>> rows = ContributionService.ranked(contributionService.rowsOf(clubId, range)).stream()
			.map(ranked -> {
				List<Object> row = new ArrayList<>(List.of(ranked.rank(), ranked.member().person().fullName()));
				row.add(null);
				row.add(ranked.member().total());
				for (ContributionSource source : ContributionSource.values()) {
					row.add(ranked.member().bySource().stream()
						.filter(total -> total.source() == source)
						.mapToLong(SourceTotalResponse::points)
						.sum());
				}
				return row;
			})
			.toList();
		return new ExportSheet("Tổng hợp", columns, rows);
	}

	private ExportSheet detailSheet(UUID clubId, ReportRange range) {
		List<ContributionRecord> records = recordRepository
			.findByClubIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThanOrderByRecordedAtAscIdAsc(clubId,
				ContributionService.startOf(range), ContributionService.endOf(range));
		Map<UUID, PersonRefResponse> names = people.of(records.stream().map(ContributionRecord::getAccountId)
			.toList());
		List<List<Object>> rows = records.stream()
			.map(record -> {
				List<Object> row = new ArrayList<>();
				row.add(MOMENT.format(record.getRecordedAt()));
				row.add(names.get(record.getAccountId()).fullName());
				row.add(SOURCE_LABELS.get(record.getSource()));
				row.add(record.getRefLabel() + ": " + record.getDetail());
				row.add(record.getPoints());
				row.add(record.getReason() == null ? "" : record.getReason());
				return row;
			})
			.toList();
		return new ExportSheet("Chi tiết", List.of("Thời điểm", "Họ tên", "Nguồn", "Nội dung", "Điểm", "Lý do"), rows);
	}

	private static String slugOr(String clubName) {
		String slug = SearchText.slug(clubName);
		return slug.isEmpty() ? "clb" : slug;
	}

}
