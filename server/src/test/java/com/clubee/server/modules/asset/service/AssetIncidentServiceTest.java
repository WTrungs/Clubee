package com.clubee.server.modules.asset.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.asset.dto.AssetIncidentPhotoResponse;
import com.clubee.server.modules.asset.dto.AssetIncidentResponse;
import com.clubee.server.modules.asset.dto.CreateIncidentRequest;
import com.clubee.server.modules.asset.entity.Asset;
import com.clubee.server.modules.asset.entity.AssetCategory;
import com.clubee.server.modules.asset.entity.AssetIncident;
import com.clubee.server.modules.asset.entity.AssetIncidentPhoto;
import com.clubee.server.modules.asset.entity.AssetLoan;
import com.clubee.server.modules.asset.repository.AssetHistoryRepository;
import com.clubee.server.modules.asset.repository.AssetIncidentPhotoRepository;
import com.clubee.server.modules.asset.repository.AssetIncidentRepository;
import com.clubee.server.modules.asset.repository.AssetLoanRepository;
import com.clubee.server.modules.asset.repository.AssetRepository;
import com.clubee.server.modules.file.api.FileCategory;
import com.clubee.server.modules.file.api.FileStorage;
import com.clubee.server.modules.file.api.StoredFileContent;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.MemberDepartments;
import com.clubee.server.modules.org.api.PermissionKey;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.Standings;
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
class AssetIncidentServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID MANAGER_ID = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-11-10T03:00:00Z");

	private static final byte[] PNG_BYTES = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 1};

	@Mock
	private AssetRepository assetRepository;

	@Mock
	private AssetLoanRepository loanRepository;

	@Mock
	private AssetHistoryRepository historyRepository;

	@Mock
	private AssetIncidentRepository incidentRepository;

	@Mock
	private AssetIncidentPhotoRepository photoRepository;

	@Mock
	private FileStorage fileStorage;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private ClubAccess clubAccess;

	@Mock
	private AccountDirectory accountDirectory;

	private AssetIncidentService incidentService;

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(NOW, ZoneId.of("Asia/Ho_Chi_Minh"));
		AssetGuard guard = new AssetGuard(membershipQuery, clubAccess, accountDirectory, mock(MemberDepartments.class));
		incidentService = new AssetIncidentService(
			assetRepository, historyRepository, incidentRepository, photoRepository, fileStorage,
			new LoanSchedules(assetRepository, loanRepository, clock), guard, clock);
	}

	@Test
	void uploadAttachAndDownloadIncidentPhoto() {
		mockManager();
		UUID fileId = UUID.randomUUID();
		UUID photoId = UUID.randomUUID();
		when(fileStorage.store(eq(FileCategory.ASSET_INCIDENT_PHOTO), eq(MANAGER_ID), eq("image/png"), any()))
			.thenReturn(fileId);
		when(photoRepository.save(any(AssetIncidentPhoto.class))).thenAnswer(inv -> {
			AssetIncidentPhoto saved = inv.getArgument(0);
			if (saved.getId() == null) {
				ReflectionTestUtils.setField(saved, "id", photoId);
			}
			return saved;
		});

		MockMultipartFile multipart = new MockMultipartFile("file", "broken.png", "image/png", PNG_BYTES);
		AssetIncidentPhotoResponse uploaded = incidentService.uploadPhoto(CLUB_ID, MANAGER_ID, multipart);
		assertThat(uploaded.id()).isEqualTo(photoId);
		assertThat(uploaded.name()).isEqualTo("broken.png");

		AssetIncidentPhoto photo = AssetIncidentPhoto.upload(CLUB_ID, fileId, "broken.png", MANAGER_ID);
		ReflectionTestUtils.setField(photo, "id", photoId);
		when(photoRepository.findByIdAndClubId(photoId, CLUB_ID)).thenReturn(Optional.of(photo));
		when(fileStorage.load(FileCategory.ASSET_INCIDENT_PHOTO, fileId))
			.thenReturn(new StoredFileContent("image/png", PNG_BYTES));

		StoredFileContent downloaded = incidentService.downloadPhoto(CLUB_ID, photoId, MANAGER_ID);
		assertThat(downloaded.contentType()).isEqualTo("image/png");
		assertThat(downloaded.content()).isEqualTo(PNG_BYTES);

		Asset asset = Asset.create(
			CLUB_ID, "Loa thùng", AssetCategory.AUDIO_LIGHTING, 2_000_000L, "Kho", null, "", 2, 0, 0, 0, MANAGER_ID);
		UUID assetId = UUID.randomUUID();
		ReflectionTestUtils.setField(asset, "id", assetId);
		when(assetRepository.findByIdAndClubIdForUpdate(assetId, CLUB_ID)).thenReturn(Optional.of(asset));
		when(photoRepository.findByIdInAndClubIdAndUploadedByAndIncidentIdIsNull(any(), eq(CLUB_ID), eq(MANAGER_ID)))
			.thenReturn(List.of(photo));
		when(accountDirectory.namesOf(Set.of(MANAGER_ID)))
			.thenReturn(Map.of(MANAGER_ID, new PersonName(MANAGER_ID, "Nguyễn Anh")));
		UUID incidentId = UUID.randomUUID();
		when(incidentRepository.save(any(AssetIncident.class))).thenAnswer(inv -> {
			AssetIncident saved = inv.getArgument(0);
			ReflectionTestUtils.setField(saved, "id", incidentId);
			return saved;
		});

		AssetIncidentResponse response = incidentService.create(CLUB_ID, assetId, MANAGER_ID, new CreateIncidentRequest(
			"DAMAGED", 1, "Rách màng loa sau sự kiện", "REPAIR", "Đem đi bảo hành", List.of(photoId)));

		assertThat(response.photoUrls()).containsExactly("/api/v1/clubs/" + CLUB_ID + "/asset-incident-photos/" + photoId);
		assertThat(photo.getIncidentId()).isEqualTo(incidentId);
		verify(photoRepository).save(photo);
	}

	@Test
	void createUpdatesAssetQuantitiesAndRecordsIncident() {
		mockManager();
		Asset asset = Asset.create(
			CLUB_ID, "Loa thùng", AssetCategory.AUDIO_LIGHTING, 2_000_000L, "Kho", null, "", 2, 0, 0, 0, MANAGER_ID);
		UUID assetId = UUID.randomUUID();
		ReflectionTestUtils.setField(asset, "id", assetId);
		when(assetRepository.findByIdAndClubIdForUpdate(assetId, CLUB_ID)).thenReturn(Optional.of(asset));
		when(accountDirectory.namesOf(Set.of(MANAGER_ID)))
			.thenReturn(Map.of(MANAGER_ID, new PersonName(MANAGER_ID, "Nguyễn Anh")));
		when(incidentRepository.save(any(AssetIncident.class))).thenAnswer(inv -> {
			AssetIncident saved = inv.getArgument(0);
			ReflectionTestUtils.setField(saved, "id", UUID.randomUUID());
			return saved;
		});

		AssetIncidentResponse response = incidentService.create(CLUB_ID, assetId, MANAGER_ID, new CreateIncidentRequest(
			"LOST", 1, "Thất lạc sau sự kiện hội trại", "RECORD", "Đang rà soát kho", List.of()));

		assertThat(response.kind()).isEqualTo("LOST");
		assertThat(response.quantity()).isEqualTo(1);
		assertThat(asset.getGoodQty()).isEqualTo(1);
		assertThat(asset.getLostQty()).isEqualTo(1);
	}

	@Test
	void createRejectsExceedingFreeQuantity() {
		mockManager();
		Asset asset = Asset.create(
			CLUB_ID, "Loa thùng", AssetCategory.AUDIO_LIGHTING, null, "Kho", null, "", 2, 0, 0, 0, MANAGER_ID);
		UUID assetId = UUID.randomUUID();
		ReflectionTestUtils.setField(asset, "id", assetId);
		when(assetRepository.findByIdAndClubIdForUpdate(assetId, CLUB_ID)).thenReturn(Optional.of(asset));
		AssetLoan promised = AssetLoan.request(CLUB_ID, assetId, "Loa thùng", UUID.randomUUID(), "Lê Hà", 1,
			"Biểu diễn cuối tuần", LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 21), NOW);
		promised.approve(MANAGER_ID, NOW);
		when(loanRepository.findActiveByAssetIds(List.of(assetId))).thenReturn(List.of(promised));

		assertThatThrownBy(() -> incidentService.create(CLUB_ID, assetId, MANAGER_ID, new CreateIncidentRequest(
			"DAMAGED", 2, "Hỏng màng loa trong kho", "REPAIR", null, List.of())))
			.isInstanceOf(BusinessException.class)
			.satisfies(ex -> {
				BusinessException refused = (BusinessException) ex;
				assertThat(refused.getErrorCode()).isEqualTo(ErrorCode.NOT_ENOUGH_AVAILABLE);
				assertThat(refused.getDetailKey()).isEqualTo("error.asset.notEnoughIncident");
				assertThat(refused.getDetailArgs()).containsExactly(1);
			});
		assertThat(asset.getGoodQty()).isEqualTo(2);
	}

	private void mockManager() {
		when(membershipQuery.findCurrent(CLUB_ID, MANAGER_ID))
			.thenReturn(Optional.of(new MembershipView(
				UUID.randomUUID(), CLUB_ID, MANAGER_ID, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1))));
		Standings.given(clubAccess, MANAGER_ID, Standings.board(CLUB_ID));
	}

}
