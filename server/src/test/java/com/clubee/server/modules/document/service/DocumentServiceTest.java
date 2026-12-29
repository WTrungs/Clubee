package com.clubee.server.modules.document.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.document.dto.DocumentDetailResponse;
import com.clubee.server.modules.document.dto.HideDocumentRequest;
import com.clubee.server.modules.document.dto.RestoreDocumentRequest;
import com.clubee.server.modules.document.entity.ClubDocument;
import com.clubee.server.modules.document.entity.DocumentOwnerType;
import com.clubee.server.modules.document.entity.DocumentVersion;
import com.clubee.server.modules.document.entity.DocumentVisibility;
import com.clubee.server.modules.document.repository.ClubDocumentRepository;
import com.clubee.server.modules.document.repository.DocumentTagRepository;
import com.clubee.server.modules.document.repository.DocumentVersionRepository;
import com.clubee.server.modules.event.api.EventTaskScopeProvider;
import com.clubee.server.modules.file.api.FileCategory;
import com.clubee.server.modules.file.api.FileStorage;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.org.api.PermissionKey;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.Standings;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.api.TermView;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class DocumentServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID BOARD_ID = UUID.randomUUID();

	private static final UUID MEMBER_ID = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-11-10T03:00:00Z");

	private static final byte[] PDF_BYTES = new byte[] { 0x25, 0x50, 0x44, 0x46, 0x2D, 0x31, 0x2E, 0x34 };

	@Mock
	private ClubDocumentRepository documentRepository;

	@Mock
	private DocumentTagRepository tagRepository;

	@Mock
	private DocumentVersionRepository versionRepository;

	@Mock
	private FileStorage fileStorage;

	@Mock
	private TermApi termApi;

	@Mock
	private EventTaskScopeProvider eventScopeProvider;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private ClubAccess clubAccess;

	@Mock
	private AccountDirectory accountDirectory;

	private DocumentService documentService;

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(NOW, ZoneId.of("Asia/Ho_Chi_Minh"));
		DocumentGuard guard = new DocumentGuard(membershipQuery, clubAccess, accountDirectory, eventScopeProvider,
			mock(DepartmentQuery.class));
		documentService = new DocumentService(
			documentRepository, tagRepository, versionRepository, fileStorage, termApi, eventScopeProvider, guard, clock);
		lenient().when(accountDirectory.namesOf(any())).thenReturn(Map.of(
			BOARD_ID, new PersonName(BOARD_ID, "Chủ nhiệm"),
			MEMBER_ID, new PersonName(MEMBER_ID, "Thành viên")));
	}

	@Test
	void uploadValidatesMagicBytesAndCreatesInitialVersion() {
		mockMember(BOARD_ID, new AccessView(
			Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"), Set.of(PermissionKey.MANAGE_DOCUMENTS)));
		UUID termId = UUID.randomUUID();
		when(termApi.findCurrent(CLUB_ID)).thenReturn(Optional.of(new TermView(
			termId, CLUB_ID, "Nhiệm kỳ 2026-2027", LocalDate.of(2026, 9, 1), LocalDate.of(2027, 8, 31), TermStatus.RUNNING)));
		UUID fileId = UUID.randomUUID();
		when(fileStorage.store(eq(FileCategory.DOCUMENT), eq(BOARD_ID), eq("application/pdf"), any()))
			.thenReturn(fileId);
		UUID docId = UUID.randomUUID();
		when(documentRepository.saveAndFlush(any(ClubDocument.class))).thenAnswer(inv -> {
			ClubDocument d = inv.getArgument(0);
			if (d.getId() == null) {
				ReflectionTestUtils.setField(d, "id", docId);
			}
			return d;
		});
		when(tagRepository.findByDocumentIdOrderByTagAsc(docId)).thenReturn(List.of());
		when(versionRepository.findByDocumentIdOrderByVersionNumberDesc(docId)).thenReturn(List.of(
			DocumentVersion.of(docId, 1, fileId, "noi-quy.pdf", PDF_BYTES.length, "application/pdf",
				"Tải lên lần đầu", BOARD_ID, "Chủ nhiệm", NOW)));

		MockMultipartFile badFile = new MockMultipartFile("file", "fake.pdf", "application/pdf", "not-a-pdf".getBytes());
		assertThatThrownBy(() -> documentService.upload(
			CLUB_ID, BOARD_ID, badFile, "Nội quy CLB", "Mô tả", "CLUB", null, null, List.of("nội quy"), "CLUB"))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.INVALID_FILE);

		MockMultipartFile pdfFile = new MockMultipartFile("file", "noi-quy.pdf", "application/pdf", PDF_BYTES);
		DocumentDetailResponse created = documentService.upload(
			CLUB_ID, BOARD_ID, pdfFile, "Nội quy CLB", "Mô tả nội quy", "CLUB", null, null, List.of("nội quy"), "CLUB");
		assertThat(created.currentVersion()).isEqualTo(1);
		assertThat(created.versions()).hasSize(1);
		assertThat(created.allowedActions()).contains("UPLOAD_VERSION", "HIDE");
	}

	@Test
	void hiddenDocumentBlocksRegularMemberAndAllowsBoardRestore() {
		mockMember(BOARD_ID, new AccessView(
			Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"), Set.of(PermissionKey.MANAGE_DOCUMENTS)));
		mockMember(MEMBER_ID, AccessView.NONE);

		UUID docId = UUID.randomUUID();
		ClubDocument doc = ClubDocument.create(
			CLUB_ID, "Tài liệu họp", "Biên bản", DocumentOwnerType.CLUB, null, "Toàn CLB",
			null, null, DocumentVisibility.CLUB, BOARD_ID, "Chủ nhiệm",
			UUID.randomUUID(), "bien-ban.pdf", PDF_BYTES.length, "application/pdf", NOW, List.of());
		ReflectionTestUtils.setField(doc, "id", docId);
		when(documentRepository.findByIdAndClubIdForUpdate(docId, CLUB_ID)).thenReturn(Optional.of(doc));
		when(documentRepository.findByIdAndClubId(docId, CLUB_ID)).thenReturn(Optional.of(doc));
		when(documentRepository.saveAndFlush(any(ClubDocument.class))).thenAnswer(inv -> inv.getArgument(0));
		when(tagRepository.findByDocumentIdOrderByTagAsc(docId)).thenReturn(List.of());
		when(versionRepository.findByDocumentIdOrderByVersionNumberDesc(docId)).thenReturn(List.of());

		DocumentDetailResponse hidden = documentService.hide(
			CLUB_ID, docId, BOARD_ID, new HideDocumentRequest("Tài liệu cũ cần ẩn", 0L));
		assertThat(hidden.hidden()).isNotNull();
		assertThat(hidden.allowedActions()).containsExactly("RESTORE");

		assertThatThrownBy(() -> documentService.get(CLUB_ID, docId, MEMBER_ID))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.DOCUMENT_HIDDEN);

		assertThatThrownBy(() -> documentService.restore(CLUB_ID, docId, MEMBER_ID, new RestoreDocumentRequest(0L)))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.FORBIDDEN);

		DocumentDetailResponse restored = documentService.restore(CLUB_ID, docId, BOARD_ID, new RestoreDocumentRequest(0L));
		assertThat(restored.hidden()).isNull();
		assertThat(restored.allowedActions()).contains("UPLOAD_VERSION", "HIDE");
	}

	private void mockMember(UUID accountId, AccessView access) {
		lenient().when(membershipQuery.findCurrent(CLUB_ID, accountId))
			.thenReturn(Optional.of(new MembershipView(
				UUID.randomUUID(), CLUB_ID, accountId, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1))));
		Standings.given(clubAccess, CLUB_ID, accountId, MemberStatus.ACTIVE, access);
	}

}
