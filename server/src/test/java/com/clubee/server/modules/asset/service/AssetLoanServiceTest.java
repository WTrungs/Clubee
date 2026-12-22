package com.clubee.server.modules.asset.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.asset.dto.AssetLoanResponse;
import com.clubee.server.modules.asset.dto.CreateLoanRequest;
import com.clubee.server.modules.asset.dto.LoanDecisionRequest;
import com.clubee.server.modules.asset.dto.ReturnIncidentInput;
import com.clubee.server.modules.asset.dto.ReturnLoanRequest;
import com.clubee.server.modules.asset.entity.Asset;
import com.clubee.server.modules.asset.entity.AssetCategory;
import com.clubee.server.modules.asset.entity.AssetIncident;
import com.clubee.server.modules.asset.entity.AssetLoan;
import com.clubee.server.modules.asset.entity.AssetLoanStatus;
import com.clubee.server.modules.asset.repository.AssetHistoryRepository;
import com.clubee.server.modules.asset.repository.AssetIncidentPhotoRepository;
import com.clubee.server.modules.asset.repository.AssetIncidentRepository;
import com.clubee.server.modules.asset.repository.AssetLoanRepository;
import com.clubee.server.modules.asset.repository.AssetRepository;
import com.clubee.server.modules.file.api.FileStorage;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.PermissionKey;
import com.clubee.server.modules.org.api.PositionRole;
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
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AssetLoanServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID MANAGER_ID = UUID.randomUUID();

	private static final UUID MEMBER_ID = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-11-10T03:00:00Z");

	private static final LocalDate TODAY = LocalDate.of(2026, 11, 10);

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

	private AssetLoanService loanService;

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(NOW, ZoneId.of("Asia/Ho_Chi_Minh"));
		AssetGuard guard = new AssetGuard(membershipQuery, clubAccess, accountDirectory);
		AssetIncidentService incidentService = new AssetIncidentService(
			assetRepository, loanRepository, historyRepository, incidentRepository, photoRepository, fileStorage, guard, clock);
		loanService = new AssetLoanService(
			assetRepository, loanRepository, historyRepository, incidentService, guard, clock);
	}

	@Test
	void requestLoanRejectsExceedingAvailable() {
		mockMember(MEMBER_ID, MemberStatus.ACTIVE, AccessView.NONE);
		Asset asset = asset(2);
		when(assetRepository.findByIdAndClubId(asset.getId(), CLUB_ID)).thenReturn(Optional.of(asset));
		when(loanRepository.sumOnLoanByAssetId(asset.getId())).thenReturn(1);

		assertThatThrownBy(() -> loanService.requestLoan(CLUB_ID, asset.getId(), MEMBER_ID, new CreateLoanRequest(
			2, "Mượn tập văn nghệ cuối tuần", TODAY, TODAY.plusDays(3))))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.NOT_ENOUGH_AVAILABLE);
	}

	@Test
	void approveAndReturnWithDamageRecordsIncidentAndUpdatesAsset() {
		mockMember(MANAGER_ID, MemberStatus.ACTIVE, new AccessView(
			Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"), Set.of(PermissionKey.MANAGE_ASSETS)));
		mockMember(MEMBER_ID, MemberStatus.ACTIVE, AccessView.NONE);
		when(accountDirectory.namesOf(any()))
			.thenReturn(Map.of(MANAGER_ID, new PersonName(MANAGER_ID, "Nguyễn Anh")));

		Asset asset = asset(3);
		AssetLoan loan = AssetLoan.request(
			CLUB_ID, asset.getId(), asset.getName(), MEMBER_ID, "Lê Hà", 2,
			"Biểu diễn cuối tuần", TODAY, TODAY.plusDays(2), NOW);
		UUID loanId = UUID.randomUUID();
		ReflectionTestUtils.setField(loan, "id", loanId);

		when(loanRepository.findByIdAndClubId(loanId, CLUB_ID)).thenReturn(Optional.of(loan));
		when(assetRepository.findByIdAndClubIdForUpdate(asset.getId(), CLUB_ID)).thenReturn(Optional.of(asset));
		when(loanRepository.sumOnLoanByAssetId(asset.getId())).thenReturn(0);
		when(loanRepository.save(any(AssetLoan.class))).thenAnswer(inv -> inv.getArgument(0));
		when(assetRepository.save(any(Asset.class))).thenAnswer(inv -> inv.getArgument(0));
		when(incidentRepository.save(any(AssetIncident.class))).thenAnswer(inv -> inv.getArgument(0));

		AssetLoanResponse approved = loanService.approve(CLUB_ID, loanId, MANAGER_ID, new LoanDecisionRequest(0L, null));
		assertThat(approved.status()).isEqualTo("ON_LOAN");
		assertThat(approved.allowedActions()).containsExactly("RECEIVE_RETURN");

		AssetLoanResponse returned = loanService.receiveReturn(CLUB_ID, loanId, MANAGER_ID, new ReturnLoanRequest(
			1, 1, 0, "Đứt dây đàn số 1 khi biểu diễn",
			new ReturnIncidentInput("REPAIR", "Thay dây mới", List.of()),
			0L));

		assertThat(returned.status()).isEqualTo("RETURNED");
		assertThat(returned.returned().good()).isEqualTo(1);
		assertThat(returned.returned().damaged()).isEqualTo(1);
		assertThat(asset.getGoodQty()).isEqualTo(2);
		assertThat(asset.getDamagedQty()).isEqualTo(1);
		verify(incidentRepository).save(any(AssetIncident.class));
	}

	@Test
	void getHidesOtherMembersLoanFromNonManager() {
		UUID otherUser = UUID.randomUUID();
		mockMember(otherUser, MemberStatus.ACTIVE, AccessView.NONE);
		AssetLoan loan = AssetLoan.request(
			CLUB_ID, UUID.randomUUID(), "Loa", MEMBER_ID, "Lê Hà", 1,
			"Mượn sự kiện", TODAY, TODAY.plusDays(1), NOW);
		UUID loanId = UUID.randomUUID();
		ReflectionTestUtils.setField(loan, "id", loanId);
		when(loanRepository.findByIdAndClubId(loanId, CLUB_ID)).thenReturn(Optional.of(loan));

		assertThatThrownBy(() -> loanService.get(CLUB_ID, loanId, otherUser))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.LOAN_NOT_FOUND);
	}

	@Test
	void rejectRequiresValidReason() {
		mockMember(MANAGER_ID, MemberStatus.ACTIVE, new AccessView(
			Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"), Set.of(PermissionKey.MANAGE_ASSETS)));
		AssetLoan loan = AssetLoan.request(
			CLUB_ID, UUID.randomUUID(), "Loa", MEMBER_ID, "Lê Hà", 1,
			"Mượn sự kiện", TODAY, TODAY.plusDays(1), NOW);
		UUID loanId = UUID.randomUUID();
		ReflectionTestUtils.setField(loan, "id", loanId);
		when(loanRepository.findByIdAndClubId(loanId, CLUB_ID)).thenReturn(Optional.of(loan));

		assertThatThrownBy(() -> loanService.reject(CLUB_ID, loanId, MANAGER_ID, new LoanDecisionRequest(0L, "abc")))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.VALIDATION);

		when(loanRepository.save(any(AssetLoan.class))).thenAnswer(inv -> inv.getArgument(0));
		when(accountDirectory.namesOf(any()))
			.thenReturn(Map.of(MANAGER_ID, new PersonName(MANAGER_ID, "Nguyễn Anh")));
		AssetLoanResponse rejected = loanService.reject(
			CLUB_ID, loanId, MANAGER_ID, new LoanDecisionRequest(0L, "CLB cần dùng cho buổi sinh hoạt"));
		assertThat(rejected.status()).isEqualTo(AssetLoanStatus.REJECTED.name());
	}

	private Asset asset(int goodQty) {
		Asset asset = Asset.create(
			CLUB_ID, "Guitar", AssetCategory.INSTRUMENT, 1_000_000L, "Kho", null, "", goodQty, 0, 0, 0, MANAGER_ID);
		ReflectionTestUtils.setField(asset, "id", UUID.randomUUID());
		return asset;
	}

	private void mockMember(UUID accountId, MemberStatus status, AccessView access) {
		when(membershipQuery.findCurrent(eq(CLUB_ID), eq(accountId)))
			.thenReturn(Optional.of(new MembershipView(UUID.randomUUID(), CLUB_ID, accountId, status, LocalDate.of(2026, 1, 1))));
		if (access != null && accountId.equals(MANAGER_ID)) {
			when(clubAccess.accessOf(CLUB_ID, accountId)).thenReturn(access);
		}
		else if (access != null) {
			org.mockito.Mockito.lenient().when(clubAccess.accessOf(CLUB_ID, accountId)).thenReturn(access);
		}
	}

}
