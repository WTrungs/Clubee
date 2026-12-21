package com.clubee.server.modules.audit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.export.ExportFormat;
import com.clubee.server.common.export.ExportedFile;
import com.clubee.server.common.export.ReportExporter;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.modules.audit.api.AuditObjectType;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.audit.dto.AuditLogEntryResponse;
import com.clubee.server.modules.audit.dto.PersonRefResponse;
import com.clubee.server.modules.audit.entity.AuditLog;
import com.clubee.server.modules.audit.repository.ActorRow;
import com.clubee.server.modules.audit.repository.AuditLogRepository;
import com.clubee.server.modules.club.api.ClubSnapshot;
import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuditLogServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-18T03:00:00Z");

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final AuditLogFilter NO_FILTER = new AuditLogFilter(null, null, null, null, null);

	private final UUID presidentId = UUID.randomUUID();

	private final UUID treasurerId = UUID.randomUUID();

	@Mock
	private AuditGate gate;

	@Mock
	private AuditLogRepository repository;

	@Mock
	private AuditTrail auditTrail;

	private AuditLogService service;

	@BeforeEach
	void setUp() {
		service = new AuditLogService(gate, repository, auditTrail, new ReportExporter(),
			Clock.fixed(NOW, ClockConfig.ZONE));
		when(gate.enter(CLUB_ID, presidentId))
			.thenReturn(new ClubSnapshot(CLUB_ID, "CLB Guitar", LocalDate.of(2020, 9, 1), false));
	}

	@Test
	void gateComesBeforeFilters() {
		UUID memberId = UUID.randomUUID();
		when(gate.enter(CLUB_ID, memberId)).thenThrow(new BusinessException(ErrorCode.FORBIDDEN));
		AuditLogFilter broken = new AuditLogFilter(null, "FOO", null, null, null);

		assertThatThrownBy(() -> service.list(CLUB_ID, memberId, broken, 0, 50))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
		verify(repository, never()).findAll(any(Specification.class), any(Pageable.class));
	}

	@Test
	void filterErrorsNameEachBadField() {
		assertFieldErrors(new AuditLogFilter(null, "FOO", null, "2026-13-01", "abc"), "objectType", "from", "to");
		assertThatThrownBy(() -> service.list(CLUB_ID, presidentId,
			new AuditLogFilter(null, null, null, "2026-12-10", "2026-12-01"), 0, 50))
			.isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getFieldErrorKeys())
				.containsExactly(Map.entry("to", "validation.report.toBeforeFrom")));
	}

	@Test
	void listIsNewestFirstWithDefaultPageSize() {
		AuditLog log = log(treasurerId, "Võ Thủ Quỹ", "CREATE_TRANSACTION", AuditObjectType.TRANSACTION, null,
			Map.of("status", "PROPOSED"), null);
		when(repository.findAll(any(Specification.class), any(Pageable.class)))
			.thenAnswer(invocation -> new PageImpl<>(List.of(log), invocation.getArgument(1), 1));

		PageResponse<AuditLogEntryResponse> page = service.list(CLUB_ID, presidentId,
			new AuditLogFilter(treasurerId.toString(), "TRANSACTION", null, "2026-12-01", "2026-12-31"), 0, 0);

		ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
		verify(repository).findAll(any(Specification.class), pageable.capture());
		assertThat(pageable.getValue().getPageSize()).isEqualTo(50);
		assertThat(pageable.getValue().getSort()).isEqualTo(Sort.by(Sort.Order.desc("occurredAt"),
			Sort.Order.desc("seq")));
		AuditLogEntryResponse entry = page.content().getFirst();
		assertThat(entry.actor()).isEqualTo(new PersonRefResponse(treasurerId, "Võ Thủ Quỹ"));
		assertThat(entry.at()).isEqualTo(NOW);
		assertThat(entry.after()).containsEntry("status", "PROPOSED");
		assertThat(entry.names()).isEmpty();
	}

	@Test
	void actorsSortByVietnameseNameAndFilterByKeyword() {
		UUID anhId = UUID.randomUUID();
		when(repository.findActors(CLUB_ID)).thenReturn(List.of(row(treasurerId, "Trần Bảo"), row(anhId, "Ánh")));

		assertThat(service.actors(CLUB_ID, presidentId, null)).containsExactly(new PersonRefResponse(anhId, "Ánh"),
			new PersonRefResponse(treasurerId, "Trần Bảo"));
		assertThat(service.actors(CLUB_ID, presidentId, "tran")).containsExactly(
			new PersonRefResponse(treasurerId, "Trần Bảo"));
	}

	@Test
	void exportChecksFormatBeforeFilters() {
		assertThatThrownBy(() -> service.export(CLUB_ID, presidentId, "csv",
			new AuditLogFilter(null, "FOO", null, null, null)))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getFieldErrorKeys()).containsOnlyKeys("format"));
		verify(auditTrail, never()).recordExport(any(), any(), any(), any(), anyLong());
	}

	@Test
	void exportListsEveryMatchingLogThenRecordsTheExport() throws Exception {
		AuditLog change = log(presidentId, "Lê Chủ Nhiệm", "CHANGE_TRANSACTION_STATUS", AuditObjectType.TRANSACTION,
			Map.of("status", "PROPOSED"), Map.of("status", "REJECTED"), "Thiếu báo giá");
		AuditLog export = log(presidentId, "Lê Chủ Nhiệm", "EXPORT_REPORT", AuditObjectType.CLUB, null, null, null);
		when(repository.findAll(any(Specification.class), any(Sort.class))).thenReturn(List.of(change, export));

		ExportedFile file = service.export(CLUB_ID, presidentId, "xlsx",
			new AuditLogFilter(null, null, null, "2026-12-01", null));

		assertThat(file.fileName()).isEqualTo("nhat-ky-clb-guitar-2026-12-18.xlsx");
		try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(file.content()))) {
			XSSFSheet sheet = workbook.getSheet("Nhật ký");
			assertThat(sheet.getRow(0).getCell(0).getStringCellValue()).isEqualTo("Nhật ký thao tác CLB Guitar");
			assertThat(sheet.getRow(1).getCell(0).getStringCellValue()).isEqualTo("Từ 2026-12-01 đến … - 2 dòng");
			assertThat(sheet.getRow(4).getCell(0).getStringCellValue()).isEqualTo("10:00 18/12/2026");
			assertThat(sheet.getRow(4).getCell(2).getStringCellValue()).isEqualTo("Đổi trạng thái giao dịch");
			assertThat(sheet.getRow(4).getCell(3).getStringCellValue()).isEqualTo("Giao dịch quỹ: Đối tượng");
			assertThat(sheet.getRow(4).getCell(4).getStringCellValue())
				.isEqualTo("Trạng thái: Chờ duyệt → Bị từ chối");
			assertThat(sheet.getRow(4).getCell(5).getStringCellValue()).isEqualTo("Thiếu báo giá");
			assertThat(sheet.getRow(5).getCell(2).getStringCellValue()).isEqualTo("Xuất báo cáo");
		}
		InOrder order = inOrder(repository, auditTrail);
		order.verify(repository).findAll(any(Specification.class), any(Sort.class));
		order.verify(auditTrail).recordExport(presidentId, CLUB_ID, "Nhật ký thao tác", ExportFormat.XLSX, 2);
	}

	private void assertFieldErrors(AuditLogFilter filter, String... fields) {
		assertThatThrownBy(() -> service.list(CLUB_ID, presidentId, filter, 0, 50))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getFieldErrorKeys()).containsOnlyKeys(fields));
	}

	private static AuditLog log(UUID actorId, String actorName, String action, AuditObjectType type,
		Map<String, Object> before, Map<String, Object> after, String reason) {
		AuditLog log = AuditLog.of(NOW, actorId, actorName, CLUB_ID, action, type, "o1", "Đối tượng", before, after,
			reason, Map.of());
		ReflectionTestUtils.setField(log, "id", UUID.randomUUID());
		return log;
	}

	private static ActorRow row(UUID actorId, String actorName) {
		return new ActorRow() {

			@Override
			public UUID getActorId() {
				return actorId;
			}

			@Override
			public String getActorName() {
				return actorName;
			}

		};
	}

}
