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
import com.clubee.server.modules.asset.dto.AssetDetailResponse;
import com.clubee.server.modules.asset.dto.AssetQuantitiesDto;
import com.clubee.server.modules.asset.dto.CreateAssetRequest;
import com.clubee.server.modules.asset.dto.UpdateAssetRequest;
import com.clubee.server.modules.asset.entity.Asset;
import com.clubee.server.modules.asset.entity.AssetCategory;
import com.clubee.server.modules.asset.entity.AssetHistory;
import com.clubee.server.modules.asset.entity.AssetHistoryKind;
import com.clubee.server.modules.asset.entity.AssetLoan;
import com.clubee.server.modules.asset.repository.AssetHistoryRepository;
import com.clubee.server.modules.asset.repository.AssetLoanRepository;
import com.clubee.server.modules.asset.repository.AssetRepository;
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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AssetServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID MANAGER_ID = UUID.randomUUID();

	private static final UUID MEMBER_ID = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-11-10T03:00:00Z");

	private static final LocalDate TODAY = LocalDate.of(2026, 11, 10);

	@Mock
	private AssetRepository assetRepository;

	@Mock
	private AssetHistoryRepository historyRepository;

	@Mock
	private AssetLoanRepository loanRepository;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private ClubAccess clubAccess;

	@Mock
	private AccountDirectory accountDirectory;

	private AssetService assetService;

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(NOW, ZoneId.of("Asia/Ho_Chi_Minh"));
		AssetGuard guard = new AssetGuard(membershipQuery, clubAccess, accountDirectory, mock(MemberDepartments.class));
		assetService = new AssetService(assetRepository, historyRepository,
			new LoanSchedules(assetRepository, loanRepository, clock), guard, clock);
	}

	@Test
	void createPersistsAssetAndCreatedHistory() {
		mockManager(MANAGER_ID);
		when(accountDirectory.namesOf(Set.of(MANAGER_ID)))
			.thenReturn(Map.of(MANAGER_ID, new PersonName(MANAGER_ID, "Nguyễn Anh")));
		when(assetRepository.save(any(Asset.class))).thenAnswer(inv -> {
			Asset saved = inv.getArgument(0);
			ReflectionTestUtils.setField(saved, "id", UUID.randomUUID());
			return saved;
		});
		when(historyRepository.findByAssetIdOrderByOccurredAtDescIdDesc(any())).thenReturn(List.of());

		AssetDetailResponse detail = assetService.create(CLUB_ID, MANAGER_ID, new CreateAssetRequest(
			"Đàn Guitar Acoustic",
			"INSTRUMENT",
			1_500_000L,
			"Phòng CLB A203",
			null,
			"Mới mua",
			new AssetQuantitiesDto(4, 1, 0, 0)));

		assertThat(detail.name()).isEqualTo("Đàn Guitar Acoustic");
		assertThat(detail.total()).isEqualTo(5);
		assertThat(detail.available()).isEqualTo(4);
		assertThat(detail.unitValue()).isEqualTo(1_500_000L);
		assertThat(detail.totalValue()).isEqualTo(7_500_000L);
		assertThat(detail.allowedActions()).containsExactly("EDIT", "REQUEST_LOAN", "RECORD_INCIDENT");

		ArgumentCaptor<AssetHistory> captor = ArgumentCaptor.forClass(AssetHistory.class);
		verify(historyRepository).save(captor.capture());
		assertThat(captor.getValue().getKind()).isEqualTo(AssetHistoryKind.CREATED);
		assertThat(captor.getValue().getSummary()).isEqualTo("Nhập tài sản, 5 chiếc");
	}

	@Test
	void getHidesValueAndHistoryFromRegularMember() {
		mockRegularMember(MEMBER_ID);
		Asset asset = Asset.create(
			CLUB_ID, "Loa kéo", AssetCategory.AUDIO_LIGHTING, 3_000_000L, "Kho B", null, "", 2, 0, 0, 0, MANAGER_ID);
		UUID assetId = UUID.randomUUID();
		ReflectionTestUtils.setField(asset, "id", assetId);
		when(assetRepository.findByIdAndClubId(assetId, CLUB_ID)).thenReturn(Optional.of(asset));
		when(loanRepository.findActiveByAssetIds(List.of(assetId))).thenReturn(List.of(
			onLoan(assetId, 1, TODAY, TODAY.plusDays(1))));

		AssetDetailResponse detail = assetService.get(CLUB_ID, assetId, MEMBER_ID);

		assertThat(detail.unitValue()).isNull();
		assertThat(detail.totalValue()).isNull();
		assertThat(detail.history()).isEmpty();
		assertThat(detail.onLoan()).isEqualTo(1);
		assertThat(detail.available()).isEqualTo(1);
		assertThat(detail.allowedActions()).containsExactly("REQUEST_LOAN");
	}

	@Test
	void updateRejectsVersionMismatchAndQuantityBelowOnLoan() {
		mockManager(MANAGER_ID);
		Asset asset = Asset.create(
			CLUB_ID, "Micro", AssetCategory.AUDIO_LIGHTING, 500_000L, "Kho", null, "", 3, 0, 0, 0, MANAGER_ID);
		UUID assetId = UUID.randomUUID();
		ReflectionTestUtils.setField(asset, "id", assetId);
		ReflectionTestUtils.setField(asset, "version", 2L);
		when(assetRepository.findByIdAndClubIdForUpdate(assetId, CLUB_ID)).thenReturn(Optional.of(asset));

		assertThatThrownBy(() -> assetService.update(CLUB_ID, assetId, MANAGER_ID, new UpdateAssetRequest(
			"Micro", "AUDIO_LIGHTING", 500_000L, "Kho", null, "",
			new AssetQuantitiesDto(3, 0, 0, 0), null, 1L)))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.VERSION_CONFLICT);

		when(loanRepository.findActiveByAssetIds(List.of(assetId))).thenReturn(List.of(
			onLoan(assetId, 2, TODAY.plusDays(10), TODAY.plusDays(12))));
		assertThatThrownBy(() -> assetService.update(CLUB_ID, assetId, MANAGER_ID, new UpdateAssetRequest(
			"Micro", "AUDIO_LIGHTING", 500_000L, "Kho", null, "",
			new AssetQuantitiesDto(1, 2, 0, 0), "Hỏng 2 chiếc", 2L)))
			.isInstanceOf(BusinessException.class)
			.satisfies(ex -> assertThat(((BusinessException) ex).getArgs()).containsExactly(2))
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.QUANTITY_BELOW_ON_LOAN);
	}

	@Test
	void loansApprovedForLaterLeaveTheAssetFreeTodayButKeepItsIncidentRoom() {
		mockManager(MANAGER_ID);
		Asset asset = Asset.create(
			CLUB_ID, "Loa kéo", AssetCategory.AUDIO_LIGHTING, null, "Kho B", null, "", 2, 0, 0, 0, MANAGER_ID);
		UUID assetId = UUID.randomUUID();
		ReflectionTestUtils.setField(asset, "id", assetId);
		when(assetRepository.findByIdAndClubId(assetId, CLUB_ID)).thenReturn(Optional.of(asset));
		when(loanRepository.findActiveByAssetIds(List.of(assetId))).thenReturn(List.of(
			onLoan(assetId, 2, TODAY.plusDays(10), TODAY.plusDays(12))));

		AssetDetailResponse detail = assetService.get(CLUB_ID, assetId, MANAGER_ID);

		assertThat(detail.onLoan()).isZero();
		assertThat(detail.available()).isEqualTo(2);
		assertThat(detail.allowedActions()).containsExactly("EDIT", "REQUEST_LOAN");
	}

	@Test
	void aFullyLentAssetCanStillBeRequestedForLater() {
		mockRegularMember(MEMBER_ID);
		Asset asset = Asset.create(
			CLUB_ID, "Loa kéo", AssetCategory.AUDIO_LIGHTING, null, "Kho B", null, "", 1, 0, 0, 0, MANAGER_ID);
		UUID assetId = UUID.randomUUID();
		ReflectionTestUtils.setField(asset, "id", assetId);
		when(assetRepository.findByIdAndClubId(assetId, CLUB_ID)).thenReturn(Optional.of(asset));
		when(loanRepository.findActiveByAssetIds(List.of(assetId))).thenReturn(List.of(
			onLoan(assetId, 1, TODAY, TODAY.plusDays(1))));

		AssetDetailResponse detail = assetService.get(CLUB_ID, assetId, MEMBER_ID);

		assertThat(detail.available()).isZero();
		assertThat(detail.allowedActions()).containsExactly("REQUEST_LOAN");
	}

	@Test
	void updateRequiresChangeNoteWhenQuantitiesChange() {
		mockManager(MANAGER_ID);
		Asset asset = Asset.create(
			CLUB_ID, "Micro", AssetCategory.AUDIO_LIGHTING, null, "Kho", null, "", 3, 0, 0, 0, MANAGER_ID);
		UUID assetId = UUID.randomUUID();
		ReflectionTestUtils.setField(asset, "id", assetId);
		when(assetRepository.findByIdAndClubIdForUpdate(assetId, CLUB_ID)).thenReturn(Optional.of(asset));

		assertThatThrownBy(() -> assetService.update(CLUB_ID, assetId, MANAGER_ID, new UpdateAssetRequest(
			"Micro", "AUDIO_LIGHTING", null, "Kho", null, "",
			new AssetQuantitiesDto(2, 1, 0, 0), "ngắn", 0L)))
			.isInstanceOf(BusinessException.class)
			.satisfies(ex -> {
				BusinessException be = (BusinessException) ex;
				assertThat(be.getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
				assertThat(be.getFieldErrorKeys()).containsKey("changeNote");
			});
	}

	private static AssetLoan onLoan(UUID assetId, int quantity, LocalDate borrowOn, LocalDate dueOn) {
		AssetLoan loan = AssetLoan.request(CLUB_ID, assetId, "Loa kéo", UUID.randomUUID(), "Lê Hà", quantity,
			"Biểu diễn cuối tuần", borrowOn, dueOn, NOW);
		ReflectionTestUtils.setField(loan, "id", UUID.randomUUID());
		loan.approve(MANAGER_ID, NOW);
		return loan;
	}

	private void mockManager(UUID accountId) {
		when(membershipQuery.findCurrent(eq(CLUB_ID), eq(accountId)))
			.thenReturn(Optional.of(new MembershipView(
				UUID.randomUUID(), CLUB_ID, accountId, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1))));
		Standings.given(clubAccess, accountId, Standings.board(CLUB_ID));
	}

	private void mockRegularMember(UUID accountId) {
		when(membershipQuery.findCurrent(eq(CLUB_ID), eq(accountId)))
			.thenReturn(Optional.of(new MembershipView(
				UUID.randomUUID(), CLUB_ID, accountId, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1))));
		Standings.given(clubAccess, accountId, Standings.member(CLUB_ID, MemberStatus.ACTIVE));
	}

}
