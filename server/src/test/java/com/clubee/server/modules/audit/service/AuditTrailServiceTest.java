package com.clubee.server.modules.audit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.export.ExportFormat;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.audit.api.AuditObjectType;
import com.clubee.server.modules.audit.api.AuditRecord;
import com.clubee.server.modules.audit.entity.AuditLog;
import com.clubee.server.modules.audit.repository.AuditLogRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AuditTrailServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-18T03:00:00Z");

	private static final UUID CLUB_ID = UUID.randomUUID();

	private final UUID actorId = UUID.randomUUID();

	private final UUID leadId = UUID.randomUUID();

	@Mock
	private AuditLogRepository repository;

	@Mock
	private AccountDirectory accountDirectory;

	private AuditTrailService service;

	@BeforeEach
	void setUp() {
		service = new AuditTrailService(repository, accountDirectory, Clock.fixed(NOW, ClockConfig.ZONE));
	}

	@Test
	void snapshotsActorAndPeopleNamesAtWriteTime() {
		when(accountDirectory.namesOf(anyCollection())).thenReturn(Map.of(actorId,
			new PersonName(actorId, "Lê Chủ Nhiệm"), leadId, new PersonName(leadId, "Trần Trưởng")));

		service.record(new AuditRecord(CLUB_ID, actorId, "TERM_EXTEND", AuditObjectType.TERM, "t1", "Nhiệm kỳ 2026",
			Map.of("eventLead", leadId.toString()), null, "Gia hạn"));

		AuditLog saved = saved();
		assertThat(saved.getOccurredAt()).isEqualTo(NOW);
		assertThat(saved.getActorName()).isEqualTo("Lê Chủ Nhiệm");
		assertThat(saved.getNames()).containsExactly(Map.entry(leadId.toString(), "Trần Trưởng"));
		assertThat(saved.getBefore()).containsEntry("eventLead", leadId.toString());
		assertThat(saved.getAfter()).isNull();
		assertThat(saved.getReason()).isEqualTo("Gia hạn");
	}

	@Test
	void exportIsLoggedOnClubWithReportFormatAndRows() {
		when(accountDirectory.namesOf(anyCollection())).thenReturn(Map.of());

		service.recordExport(actorId, CLUB_ID, "Báo cáo thu chi", ExportFormat.PDF, 7);

		AuditLog saved = saved();
		assertThat(saved.getActorName()).isEqualTo(AuditTrailService.UNKNOWN_PERSON);
		assertThat(saved.getAction()).isEqualTo("EXPORT_REPORT");
		assertThat(saved.getObjectType()).isEqualTo(AuditObjectType.CLUB);
		assertThat(saved.getObjectId()).isEqualTo(CLUB_ID.toString());
		assertThat(saved.getObjectLabel()).isEqualTo("Báo cáo thu chi");
		assertThat(saved.getAfter()).containsExactly(Map.entry("report", "Báo cáo thu chi"),
			Map.entry("format", "PDF"), Map.entry("rows", 7L));
		assertThat(saved.getNames()).isEmpty();
	}

	private AuditLog saved() {
		ArgumentCaptor<AuditLog> saved = ArgumentCaptor.forClass(AuditLog.class);
		verify(repository).save(saved.capture());
		return saved.getValue();
	}

}
