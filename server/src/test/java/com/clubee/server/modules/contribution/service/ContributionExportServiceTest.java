package com.clubee.server.modules.contribution.service;

import static com.clubee.server.modules.contribution.service.ContributionFixtures.BOARD;
import static com.clubee.server.modules.contribution.service.ContributionFixtures.CLUB_ID;
import static com.clubee.server.modules.contribution.service.ContributionFixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.export.ExportFormat;
import com.clubee.server.common.export.ExportedFile;
import com.clubee.server.common.export.ReportExporter;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.contribution.api.ContributionRefType;
import com.clubee.server.modules.contribution.dto.PersonRefResponse;
import com.clubee.server.modules.contribution.dto.SourceTotalResponse;
import com.clubee.server.modules.contribution.entity.ContributionRecord;
import com.clubee.server.modules.contribution.entity.ContributionSource;
import com.clubee.server.modules.contribution.repository.ContributionRecordRepository;
import com.clubee.server.modules.report.api.ReportPeriodApi;
import com.clubee.server.modules.report.api.ReportPeriodQuery;
import com.clubee.server.modules.report.api.ReportRange;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ContributionExportServiceTest {

	private static final ReportPeriodQuery DECEMBER = new ReportPeriodQuery("MONTH", "2026-12", null, null);

	private static final ReportRange RANGE = new ReportRange("Tháng 12/2026", LocalDate.of(2026, 12, 1),
		LocalDate.of(2026, 12, 31));

	private final UUID presidentId = UUID.randomUUID();

	private final UUID anId = UUID.randomUUID();

	private final UUID binhId = UUID.randomUUID();

	@Mock
	private ContributionGate gate;

	@Mock
	private ContributionService contributionService;

	@Mock
	private ContributionRecordRepository recordRepository;

	@Mock
	private ContributionPeople people;

	@Mock
	private ReportPeriodApi periodApi;

	private ContributionExportService service;

	@Mock
	private AuditTrail auditTrail;

	@BeforeEach
	void setUp() {
		service = new ContributionExportService(gate, contributionService, recordRepository, people, periodApi,
			new ReportExporter(), auditTrail, Clock.fixed(NOW, ClockConfig.ZONE));
		when(gate.enter(CLUB_ID, presidentId)).thenReturn(ContributionFixtures.viewer(presidentId, BOARD));
		when(gate.enter(CLUB_ID, anId)).thenReturn(ContributionFixtures.viewer(anId, Set.of()));
		when(periodApi.resolve(CLUB_ID, DECEMBER)).thenReturn(RANGE);
		PersonRefResponse binh = new PersonRefResponse(binhId, "Đỗ Thị Bình");
		PersonRefResponse an = new PersonRefResponse(anId, "Nguyễn Văn An");
		when(contributionService.rowsOf(CLUB_ID, RANGE)).thenReturn(List.of(
			new MemberTotal(binh, null, 15, List.of(new SourceTotalResponse(ContributionSource.ATTENDANCE, 10, 1),
				new SourceTotalResponse(ContributionSource.MANUAL, 5, 1))),
			new MemberTotal(an, null, 15, List.of(new SourceTotalResponse(ContributionSource.TASK, 15, 2))),
			new MemberTotal(new PersonRefResponse(presidentId, "Lê Chủ Nhiệm"), null, 0, List.of())));
		when(recordRepository.findByClubIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThanOrderByRecordedAtAscIdAsc(
			eq(CLUB_ID), any(), any())).thenReturn(List.of(
				ContributionFixtures.persisted(ContributionRecord.automatic(CLUB_ID, binhId,
					ContributionSource.ATTENDANCE, ContributionRefType.SESSION, UUID.randomUUID(), null,
					"Họp tháng (05/12/2026)", "Có mặt", 10, UUID.randomUUID(), Instant.parse("2026-12-05T12:30:00Z"))),
				ContributionFixtures.persisted(ContributionRecord.manual(CLUB_ID, binhId, 5, "Hỗ trợ trực", presidentId,
					Instant.parse("2026-12-10T02:00:00Z")))));
		when(people.of(anyCollection())).thenAnswer(invocation -> {
			Collection<UUID> ids = invocation.getArgument(0);
			return ids.stream().distinct().collect(Collectors.toMap(id -> id,
				id -> new PersonRefResponse(id, id.equals(binhId) ? "Đỗ Thị Bình" : "Người khác")));
		});
	}

	@Test
	void checksBoardThenFormatThenPeriod() {
		assertThatThrownBy(() -> service.export(CLUB_ID, anId, "xls", DECEMBER))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN);
				assertThat(error.getDetailKey()).isEqualTo("error.contribution.forbidden.export");
			});
		ReportPeriodQuery broken = new ReportPeriodQuery(null, null, null, null);
		assertThatThrownBy(() -> service.export(CLUB_ID, presidentId, "xls", broken))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getFieldErrorKeys()).containsOnlyKeys("format"));
		verify(periodApi, never()).resolve(CLUB_ID, broken);
		verify(auditTrail, never()).recordExport(any(), any(), any(), any(), anyLong());
	}

	@Test
	void workbookHasRankedSummaryAndDetailWithoutEmptyColumns() throws Exception {
		ExportedFile file = service.export(CLUB_ID, presidentId, "xlsx", DECEMBER);

		assertThat(file.fileName()).isEqualTo("diem-dong-gop-clb-guitar-2026-12-18.xlsx");
		try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(file.content()))) {
			XSSFSheet summary = workbook.getSheet("Tổng hợp");
			assertThat(summary.getRow(0).getCell(0).getStringCellValue())
				.isEqualTo("Báo cáo điểm đóng góp - CLB Guitar");
			assertThat(summary.getRow(1).getCell(0).getStringCellValue())
				.isEqualTo("Kỳ Tháng 12/2026 (01/12/2026 – 31/12/2026)");
			assertThat(texts(summary.getRow(3))).containsExactly("Hạng", "Họ tên", "Tổng", "Điểm danh",
				"Sửa điểm danh", "Công việc", "Vai trò BTC", "Điều chỉnh thủ công");
			assertThat(summary.getRow(4).getCell(0).getNumericCellValue()).isEqualTo(1);
			assertThat(summary.getRow(5).getCell(0).getNumericCellValue()).isEqualTo(1);
			assertThat(summary.getRow(6).getCell(0).getNumericCellValue()).isEqualTo(3);
			assertThat(summary.getRow(4).getCell(7).getNumericCellValue()).isEqualTo(5);
			XSSFSheet detail = workbook.getSheet("Chi tiết");
			assertThat(texts(detail.getRow(3))).containsExactly("Thời điểm", "Họ tên", "Nguồn", "Nội dung", "Điểm",
				"Lý do");
			assertThat(detail.getRow(4).getCell(0).getStringCellValue()).isEqualTo("05/12/2026 19:30");
			assertThat(detail.getRow(4).getCell(3).getStringCellValue()).isEqualTo("Họp tháng (05/12/2026): Có mặt");
			assertThat(detail.getRow(5).getCell(2).getStringCellValue()).isEqualTo("Điều chỉnh thủ công");
			assertThat(detail.getRow(5).getCell(5).getStringCellValue()).isEqualTo("Hỗ trợ trực");
		}
		verify(auditTrail).recordExport(presidentId, CLUB_ID, "Báo cáo điểm đóng góp", ExportFormat.XLSX, 3);
	}

	@Test
	void pdfIsProducedForTheSameReport() {
		ExportedFile file = service.export(CLUB_ID, presidentId, "pdf", DECEMBER);

		assertThat(file.fileName()).isEqualTo("diem-dong-gop-clb-guitar-2026-12-18.pdf");
		assertThat(file.contentType()).isEqualTo("application/pdf");
		assertThat(new String(file.content(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
	}

	private static List<String> texts(Row row) {
		List<String> texts = new ArrayList<>();
		row.forEach(cell -> texts.add(cell.getStringCellValue()));
		return texts;
	}

}
