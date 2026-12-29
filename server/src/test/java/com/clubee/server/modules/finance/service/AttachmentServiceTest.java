package com.clubee.server.modules.finance.service;

import static com.clubee.server.modules.finance.service.FinanceFixtures.CLUB_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.file.api.FileCategory;
import com.clubee.server.modules.file.api.FileStorage;
import com.clubee.server.modules.file.api.StoredFileView;
import com.clubee.server.modules.finance.dto.FileRefResponse;
import com.clubee.server.modules.finance.entity.AdvanceStatus;
import com.clubee.server.modules.finance.repository.AdvanceRepository;
import com.clubee.server.modules.finance.repository.FinanceAttachmentRepository;
import com.clubee.server.modules.org.api.Permission;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

@ExtendWith(MockitoExtension.class)
class AttachmentServiceTest {

	private static final byte[] PDF = {'%', 'P', 'D', 'F', '-', '1', '.', '7'};

	private final UUID accountId = UUID.randomUUID();

	@Mock
	private FinanceGate gate;

	@Mock
	private FileStorage fileStorage;

	@Mock
	private FinanceAttachmentRepository attachmentRepository;

	@Mock
	private AdvanceRepository advanceRepository;

	private AttachmentService service;

	@BeforeEach
	void setUp() {
		service = new AttachmentService(gate, fileStorage, attachmentRepository, advanceRepository);
	}

	@Test
	void plainMemberIsRejectedBeforeFileIsRead() throws Exception {
		when(gate.enterForWrite(CLUB_ID, accountId)).thenReturn(FinanceFixtures.viewer(accountId, Set.of()));
		when(gate.permissionsAnywhere(CLUB_ID, accountId)).thenReturn(Set.of());
		MultipartFile file = mock(MultipartFile.class);

		assertCode(() -> service.upload(CLUB_ID, accountId, file), ErrorCode.FORBIDDEN);
		verifyNoInteractions(file, fileStorage);
	}

	@Test
	void eventLeadMayUploadButTheOutsideCrewMayNot() {
		UUID eventId = UUID.randomUUID();
		when(gate.enterForWrite(CLUB_ID, accountId)).thenReturn(FinanceFixtures.outsider(accountId, eventId))
			.thenReturn(FinanceFixtures.eventLead(accountId, eventId));

		assertCode(() -> service.upload(CLUB_ID, accountId, null), ErrorCode.FORBIDDEN);
		assertCode(() -> service.upload(CLUB_ID, accountId, null), ErrorCode.VALIDATION);
	}

	@Test
	void departmentLeadMayUploadQuotation() {
		when(gate.enterForWrite(CLUB_ID, accountId)).thenReturn(FinanceFixtures.viewer(accountId, Set.of()));
		when(gate.permissionsAnywhere(CLUB_ID, accountId)).thenReturn(Set.of(Permission.FIN_01));
		UUID fileId = UUID.randomUUID();
		when(fileStorage.store(eq(FileCategory.FINANCE_ATTACHMENT), eq(accountId), eq("application/pdf"),
			eq("bao-gia.pdf"), any())).thenReturn(fileId);
		when(fileStorage.describe(List.of(fileId))).thenReturn(List.of(new StoredFileView(fileId,
			FileCategory.FINANCE_ATTACHMENT, accountId, "bao-gia.pdf", PDF.length, "application/pdf")));

		FileRefResponse ref = service.upload(CLUB_ID, accountId,
			new MockMultipartFile("file", "C:\\tai-lieu\\bao-gia.pdf", "application/pdf", PDF));

		assertThat(ref.id()).isEqualTo(fileId);
		assertThat(ref.name()).isEqualTo("bao-gia.pdf");
		verify(attachmentRepository).saveAndFlush(any());
	}

	@Test
	void memberHoldingAdvanceMayUploadSettlementVoucher() {
		when(gate.enterForWrite(CLUB_ID, accountId)).thenReturn(FinanceFixtures.viewer(accountId, Set.of()));
		when(gate.permissionsAnywhere(CLUB_ID, accountId)).thenReturn(Set.of());
		when(advanceRepository.existsByClubIdAndRequesterIdAndStatusIn(CLUB_ID, accountId, AdvanceStatus.HELD))
			.thenReturn(true);
		UUID fileId = UUID.randomUUID();
		when(fileStorage.store(eq(FileCategory.FINANCE_ATTACHMENT), eq(accountId), eq("application/pdf"),
			eq("hoa-don.pdf"), any())).thenReturn(fileId);
		when(fileStorage.describe(List.of(fileId))).thenReturn(List.of(new StoredFileView(fileId,
			FileCategory.FINANCE_ATTACHMENT, accountId, "hoa-don.pdf", PDF.length, "application/pdf")));

		FileRefResponse ref = service.upload(CLUB_ID, accountId,
			new MockMultipartFile("file", "hoa-don.pdf", "application/pdf", PDF));

		assertThat(ref.id()).isEqualTo(fileId);
	}

	@Test
	void rejectsWrongTypeEmptyFileAndFakeContent() {
		when(gate.enterForWrite(CLUB_ID, accountId))
			.thenReturn(FinanceFixtures.viewer(accountId, FinanceFixtures.treasurer()));

		assertCode(() -> service.upload(CLUB_ID, accountId,
			new MockMultipartFile("file", "virus.exe", "application/octet-stream", PDF)), ErrorCode.INVALID_FILE);
		assertCode(() -> service.upload(CLUB_ID, accountId,
			new MockMultipartFile("file", "rong.pdf", "application/pdf", new byte[0])), ErrorCode.INVALID_FILE);
		assertCode(() -> service.upload(CLUB_ID, accountId,
			new MockMultipartFile("file", "gia.pdf", "application/pdf", "khong phai pdf".getBytes())),
			ErrorCode.INVALID_FILE);
		assertCode(() -> service.upload(CLUB_ID, accountId,
			new MockMultipartFile("file", "anh.png", "image/jpeg", PDF)), ErrorCode.INVALID_FILE);
		assertCode(() -> service.upload(CLUB_ID, accountId, null), ErrorCode.VALIDATION);
		verifyNoInteractions(fileStorage);
	}

	private static void assertCode(Runnable call, ErrorCode code) {
		assertThatThrownBy(call::run).isInstanceOfSatisfying(BusinessException.class,
			error -> assertThat(error.getErrorCode()).isEqualTo(code));
	}

}
