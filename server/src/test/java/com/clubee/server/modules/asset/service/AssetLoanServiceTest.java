package com.clubee.server.modules.asset.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.asset.dto.ApproveLoanRequest;
import com.clubee.server.modules.asset.dto.AssetLoanResponse;
import com.clubee.server.modules.asset.dto.CreateLoanRequest;
import com.clubee.server.modules.asset.dto.LoanBlockerResponse;
import com.clubee.server.modules.asset.dto.LoanDecisionRequest;
import com.clubee.server.modules.asset.dto.LoanProgramResponse;
import com.clubee.server.modules.asset.dto.ReturnIncidentInput;
import com.clubee.server.modules.asset.dto.ReturnLoanRequest;
import com.clubee.server.modules.asset.dto.WithdrawLoanRequest;
import com.clubee.server.modules.asset.entity.Asset;
import com.clubee.server.modules.asset.entity.AssetCategory;
import com.clubee.server.modules.asset.entity.AssetHistory;
import com.clubee.server.modules.asset.entity.AssetIncident;
import com.clubee.server.modules.asset.entity.AssetLoan;
import com.clubee.server.modules.asset.entity.AssetLoanStatus;
import com.clubee.server.modules.asset.entity.LoanProgramType;
import com.clubee.server.modules.asset.repository.AssetHistoryRepository;
import com.clubee.server.modules.asset.repository.AssetIncidentPhotoRepository;
import com.clubee.server.modules.asset.repository.AssetIncidentRepository;
import com.clubee.server.modules.asset.repository.AssetLoanRepository;
import com.clubee.server.modules.asset.repository.AssetRepository;
import com.clubee.server.modules.asset.repository.LoanIncidentCount;
import com.clubee.server.modules.attendance.api.SessionProgram;
import com.clubee.server.modules.attendance.api.SessionProgramQuery;
import com.clubee.server.modules.event.api.EventProgramQuery;
import com.clubee.server.modules.file.api.FileStorage;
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
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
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

	private static final AccessView MANAGER = new AccessView(
		Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"), Set.of(PermissionKey.MANAGE_ASSETS));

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

	@Mock
	private EventProgramQuery eventPrograms;

	@Mock
	private SessionProgramQuery sessionPrograms;

	@Mock
	private AssetNotices notices;

	@Mock
	private ClubMutationLock locks;

	private AssetLoanService loanService;

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(NOW, ZoneId.of("Asia/Ho_Chi_Minh"));
		AssetGuard guard = new AssetGuard(membershipQuery, clubAccess, accountDirectory, mock(MemberDepartments.class));
		LoanSchedules schedules = new LoanSchedules(assetRepository, loanRepository, clock);
		AssetIncidentService incidentService = new AssetIncidentService(assetRepository, historyRepository,
			incidentRepository, photoRepository, fileStorage, schedules, guard, clock);
		loanService = new AssetLoanService(assetRepository, loanRepository, historyRepository, incidentService,
			new LoanPrograms(eventPrograms, sessionPrograms, clock), schedules,
			new AssetLoanViews(incidentRepository, schedules, guard, clock), guard, notices, locks, clock);
	}

	@Test
	void everyDecisionAboutALoanLocksTheClubFirst() {
		UUID loanId = UUID.randomUUID();
		doThrow(new IllegalStateException("locked")).when(locks).acquire(CLUB_ID);

		assertThatThrownBy(() -> loanService.requestLoan(CLUB_ID, UUID.randomUUID(), MEMBER_ID, null))
			.isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> loanService.approve(CLUB_ID, loanId, MANAGER_ID, null))
			.isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> loanService.withdraw(CLUB_ID, loanId, MEMBER_ID, null))
			.isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> loanService.reject(CLUB_ID, loanId, MANAGER_ID, null))
			.isInstanceOf(IllegalStateException.class);
		verifyNoInteractions(membershipQuery, assetRepository, loanRepository);
	}

	@Test
	void requestLoanRejectsExceedingAvailable() {
		mockMember(MEMBER_ID, MemberStatus.ACTIVE, AccessView.NONE);
		Asset asset = asset(2);
		when(assetRepository.findByIdAndClubId(asset.getId(), CLUB_ID)).thenReturn(Optional.of(asset));
		activeLoans(asset, onLoan(asset, 1, TODAY.plusDays(2), TODAY.plusDays(4)));

		BusinessException oneLeft = refusal(() -> loanService.requestLoan(
			CLUB_ID, asset.getId(), MEMBER_ID, request(2, TODAY, TODAY.plusDays(3))));
		assertThat(oneLeft.getErrorCode()).isEqualTo(ErrorCode.NOT_ENOUGH_AVAILABLE);
		assertThat(oneLeft.getDetailKey()).isEqualTo("error.asset.rangeShort");
		assertThat(oneLeft.getDetailArgs()).containsExactly("10/11/2026", "13/11/2026", 1);

		activeLoans(asset, onLoan(asset, 2, TODAY.plusDays(2), TODAY.plusDays(4)));
		BusinessException noneLeft = refusal(() -> loanService.requestLoan(
			CLUB_ID, asset.getId(), MEMBER_ID, request(1, TODAY, TODAY.plusDays(3))));
		assertThat(noneLeft.getDetailKey()).isEqualTo("error.asset.rangeEmpty");
		assertThat(noneLeft.getDetailArgs()).containsExactly("10/11/2026", "13/11/2026");
	}

	@Test
	void requestLoanChecksTheRequestBeforeTheStock() {
		mockMember(MEMBER_ID, MemberStatus.ACTIVE, AccessView.NONE);
		Asset asset = asset(2);
		when(assetRepository.findByIdAndClubId(asset.getId(), CLUB_ID)).thenReturn(Optional.of(asset));

		BusinessException invalid = refusal(() -> loanService.requestLoan(CLUB_ID, asset.getId(), MEMBER_ID,
			new CreateLoanRequest(5, "tập", TODAY.minusDays(1), TODAY.plusDays(120), "EVENT", "khong-co")));
		assertThat(invalid.getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
		assertThat(invalid.getFieldErrorKeys()).containsOnlyKeys("purpose", "borrowOn", "dueOn", "programId");

		BusinessException overGood = refusal(() -> loanService.requestLoan(
			CLUB_ID, asset.getId(), MEMBER_ID, request(3, TODAY, TODAY.plusDays(3))));
		assertThat(overGood.getErrorCode()).isEqualTo(ErrorCode.NOT_ENOUGH_AVAILABLE);
		assertThat(overGood.getDetailKey()).isEqualTo("error.asset.goodShort");
		assertThat(overGood.getDetailArgs()).containsExactly(2);

		Asset broken = asset(0);
		when(assetRepository.findByIdAndClubId(broken.getId(), CLUB_ID)).thenReturn(Optional.of(broken));
		BusinessException noGood = refusal(() -> loanService.requestLoan(
			CLUB_ID, broken.getId(), MEMBER_ID, request(1, TODAY, TODAY)));
		assertThat(noGood.getDetailKey()).isEqualTo("error.asset.goodEmpty");
		verify(loanRepository, never()).saveAndFlush(any());
	}

	@Test
	void requestLoanIsClosedToMembersOnLeaveBeforeTheRequestIsRead() {
		mockMember(MEMBER_ID, MemberStatus.ON_LEAVE, AccessView.NONE);
		Asset asset = asset(2);
		when(assetRepository.findByIdAndClubId(asset.getId(), CLUB_ID)).thenReturn(Optional.of(asset));

		BusinessException refused = refusal(() -> loanService.requestLoan(
			CLUB_ID, asset.getId(), MEMBER_ID, new CreateLoanRequest(null, null, null, null, null, null)));

		assertThat(refused.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN);
	}

	@Test
	void requestLoanKeepsTheProgramNameOfTheMomentItWasSent() {
		mockMember(MEMBER_ID, MemberStatus.PROBATION, AccessView.NONE);
		when(accountDirectory.namesOf(any())).thenReturn(Map.of(MEMBER_ID, new PersonName(MEMBER_ID, "Lê Hà")));
		Asset asset = asset(2);
		when(assetRepository.findByIdAndClubId(asset.getId(), CLUB_ID)).thenReturn(Optional.of(asset));
		UUID sessionId = UUID.randomUUID();
		when(sessionPrograms.unfinishedPrograms(CLUB_ID, TODAY.plusDays(60))).thenReturn(List.of(
			new SessionProgram(sessionId, "Sinh hoạt tuần", NOW.plusSeconds(86_400), NOW.plusSeconds(93_600))));
		activeLoans(asset, onLoan(asset, 2, TODAY.plusDays(5), TODAY.plusDays(6)));
		savesLoans();

		AssetLoanResponse sent = loanService.requestLoan(CLUB_ID, asset.getId(), MEMBER_ID, new CreateLoanRequest(
			2, " Mượn tập văn nghệ ", TODAY.plusDays(1), TODAY.plusDays(4), "SESSION", sessionId.toString()));

		assertThat(sent.status()).isEqualTo("PENDING");
		assertThat(sent.purpose()).isEqualTo("Mượn tập văn nghệ");
		assertThat(sent.program()).isEqualTo(
			new LoanProgramResponse(LoanProgramType.SESSION, sessionId, "Sinh hoạt tuần ngày 11/11/2026"));
		assertThat(sent.allowedActions()).containsExactly("WITHDRAW");
		assertThat(sent.priority()).isNull();
		assertThat(sent.approveConflicts()).isEmpty();
		assertThat(sent.actionRequired()).isFalse();
		assertThat(sent.borrowerDepartment()).isNull();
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
		activeLoans(asset, loan);
		savesLoans();
		when(assetRepository.save(any(Asset.class))).thenAnswer(inv -> inv.getArgument(0));
		when(incidentRepository.save(any(AssetIncident.class))).thenAnswer(inv -> inv.getArgument(0));

		AssetLoanResponse approved = loanService.approve(CLUB_ID, loanId, MANAGER_ID, new ApproveLoanRequest(0L, null));
		assertThat(approved.status()).isEqualTo("ON_LOAN");
		assertThat(approved.awaitingPickup()).isFalse();
		assertThat(approved.priority()).isNull();
		assertThat(approved.allowedActions()).containsExactly("RECEIVE_RETURN");
		assertThat(lastHistorySummary()).isEqualTo("Cho Lê Hà mượn 2 chiếc");
		verify(notices).approved(loan, TODAY);

		when(incidentRepository.countByLoanIds(List.of(loanId))).thenReturn(List.of(new LoanIncidentCount(loanId, 1L)));

		AssetLoanResponse returned = loanService.receiveReturn(CLUB_ID, loanId, MANAGER_ID, new ReturnLoanRequest(
			1, 1, 0, "Đứt dây đàn số 1 khi biểu diễn",
			new ReturnIncidentInput("REPAIR", "Thay dây mới", List.of()),
			0L));

		assertThat(returned.status()).isEqualTo("RETURNED");
		assertThat(returned.returned().good()).isEqualTo(1);
		assertThat(returned.returned().damaged()).isEqualTo(1);
		assertThat(returned.incidentCount()).isEqualTo(1);
		assertThat(asset.getGoodQty()).isEqualTo(2);
		assertThat(asset.getDamagedQty()).isEqualTo(1);
		verify(incidentRepository).save(any(AssetIncident.class));
		verify(notices).returned(loan);
	}

	@Test
	void approveLooksOnlyAtTheDaysOfTheLoan() {
		mockManagerAndBorrower();
		Asset asset = asset(2);
		AssetLoan loan = pending(asset, 2, TODAY.plusDays(3), TODAY.plusDays(4));
		stored(asset, loan);
		activeLoans(asset, onLoan(asset, 2, TODAY, TODAY.plusDays(2)), loan);
		savesLoans();

		AssetLoanResponse approved = loanService.approve(
			CLUB_ID, loan.getId(), MANAGER_ID, new ApproveLoanRequest(0L, false));

		assertThat(approved.awaitingPickup()).isTrue();
		assertThat(approved.overdue()).isFalse();
		assertThat(lastHistorySummary()).isEqualTo("Duyệt cho Lê Hà mượn 2 chiếc từ 13/11/2026");
	}

	@Test
	void approveIsRefusedWhenTheDaysAreTaken() {
		mockManagerAndBorrower();
		Asset asset = asset(2);
		AssetLoan loan = pending(asset, 2, TODAY.plusDays(2), TODAY.plusDays(4));
		stored(asset, loan);
		activeLoans(asset, onLoan(asset, 1, TODAY, TODAY.plusDays(2)), loan);

		BusinessException refused = refusal(() -> loanService.approve(
			CLUB_ID, loan.getId(), MANAGER_ID, new ApproveLoanRequest(0L, true)));

		assertThat(refused.getErrorCode()).isEqualTo(ErrorCode.NOT_ENOUGH_AVAILABLE);
		assertThat(refused.getDetailArgs()).containsExactly("12/11/2026", "14/11/2026", 1);
		assertThat(loan.getStatus()).isEqualTo(AssetLoanStatus.PENDING);
	}

	@Test
	void approvingAheadOfAHigherPriorityRequestNeedsConfirmation() {
		mockManagerAndBorrower();
		Asset asset = asset(1);
		AssetLoan personal = pending(asset, 1, TODAY.plusDays(1), TODAY.plusDays(4));
		AssetLoan program = pending(asset, 1, TODAY.plusDays(2), TODAY.plusDays(3))
			.forProgram(LoanProgramType.EVENT, UUID.randomUUID(), "Đêm nhạc");
		ReflectionTestUtils.setField(program, "borrowerName", "Lý Tuấn Kiệt");
		stored(asset, personal);
		activeLoans(asset, personal, program);
		savesLoans();

		BusinessException refused = refusal(() -> loanService.approve(
			CLUB_ID, personal.getId(), MANAGER_ID, new ApproveLoanRequest(0L, null)));
		assertThat(refused.getErrorCode()).isEqualTo(ErrorCode.PRIORITY_CONFLICT);
		assertThat(refused.getArgs()).containsExactly("Lý Tuấn Kiệt");
		assertThat(personal.getStatus()).isEqualTo(AssetLoanStatus.PENDING);

		AssetLoanResponse approved = loanService.approve(
			CLUB_ID, personal.getId(), MANAGER_ID, new ApproveLoanRequest(0L, true));
		assertThat(approved.status()).isEqualTo("ON_LOAN");
	}

	@Test
	void approveChecksVersionThenStateThenBorrowerBeforeTheStock() {
		mockMember(MANAGER_ID, MemberStatus.ACTIVE, MANAGER);
		mockMember(MEMBER_ID, MemberStatus.ON_LEAVE, AccessView.NONE);
		AssetLoan loan = pending(asset(1), 1, TODAY, TODAY);
		when(loanRepository.findByIdAndClubId(loan.getId(), CLUB_ID)).thenReturn(Optional.of(loan));

		BusinessException stale = refusal(() -> loanService.approve(
			CLUB_ID, loan.getId(), MANAGER_ID, new ApproveLoanRequest(3L, true)));
		BusinessException borrowerGone = refusal(() -> loanService.approve(
			CLUB_ID, loan.getId(), MANAGER_ID, new ApproveLoanRequest(0L, true)));
		loan.withdraw(NOW);
		BusinessException decided = refusal(() -> loanService.approve(
			CLUB_ID, loan.getId(), MANAGER_ID, new ApproveLoanRequest(0L, true)));

		assertThat(stale.getErrorCode()).isEqualTo(ErrorCode.VERSION_CONFLICT);
		assertThat(borrowerGone.getErrorCode()).isEqualTo(ErrorCode.BORROWER_NOT_MEMBER);
		assertThat(decided.getErrorCode()).isEqualTo(ErrorCode.LOAN_NOT_PENDING);
		verify(assetRepository, never()).findByIdAndClubIdForUpdate(any(), any());
	}

	@Test
	void onlyTheBorrowerWithdrawsAPendingLoan() {
		mockMember(MANAGER_ID, MemberStatus.ACTIVE, null);
		mockMember(MEMBER_ID, MemberStatus.ON_LEAVE, AccessView.NONE);
		AssetLoan loan = pending(asset(1), 1, TODAY, TODAY);
		when(loanRepository.findByIdAndClubId(loan.getId(), CLUB_ID)).thenReturn(Optional.of(loan));
		savesLoans();

		BusinessException notMine = refusal(() -> loanService.withdraw(
			CLUB_ID, loan.getId(), MANAGER_ID, new WithdrawLoanRequest(0L)));
		assertThat(notMine.getErrorCode()).isEqualTo(ErrorCode.LOAN_NOT_FOUND);
		BusinessException stale = refusal(() -> loanService.withdraw(
			CLUB_ID, loan.getId(), MEMBER_ID, new WithdrawLoanRequest(null)));
		assertThat(stale.getErrorCode()).isEqualTo(ErrorCode.VERSION_CONFLICT);

		AssetLoanResponse withdrawn = loanService.withdraw(
			CLUB_ID, loan.getId(), MEMBER_ID, new WithdrawLoanRequest(0L));
		assertThat(withdrawn.status()).isEqualTo("WITHDRAWN");
		assertThat(withdrawn.withdrawnAt()).isEqualTo(NOW);
		assertThat(withdrawn.allowedActions()).isEmpty();
		verifyNoInteractions(historyRepository, notices);

		BusinessException again = refusal(() -> loanService.withdraw(
			CLUB_ID, loan.getId(), MEMBER_ID, new WithdrawLoanRequest(0L)));
		assertThat(again.getErrorCode()).isEqualTo(ErrorCode.LOAN_NOT_PENDING);
	}

	@Test
	void listShowsPendingLoansByPriorityThenTheLateOnesThenTheRestNewestFirst() {
		mockMember(MANAGER_ID, MemberStatus.ACTIVE, MANAGER);
		Asset asset = asset(1);
		AssetLoan personal = pending(asset, 1, TODAY.plusDays(1), TODAY.plusDays(2));
		AssetLoan program = pending(asset, 1, TODAY.plusDays(1), TODAY.plusDays(4))
			.forProgram(LoanProgramType.EVENT, UUID.randomUUID(), "Đêm nhạc");
		AssetLoan late = onLoan(asset, 1, TODAY.minusDays(5), TODAY.minusDays(1));
		AssetLoan running = onLoan(asset, 1, TODAY.minusDays(1), TODAY.plusDays(1));
		AssetLoan oldReject = rejected(asset, NOW.minusSeconds(600));
		AssetLoan newReject = rejected(asset, NOW.minusSeconds(60));
		when(loanRepository.findFiltered(CLUB_ID, null, null, null))
			.thenReturn(List.of(oldReject, running, personal, newReject, late, program));
		when(assetRepository.findByIdIn(Set.of(asset.getId()))).thenReturn(List.of(asset));
		activeLoans(asset, running, personal, late, program);

		List<AssetLoanResponse> rows = managerList(false, null).content();

		assertThat(rows).extracting(AssetLoanResponse::id).containsExactly(program.getId(), personal.getId(),
			late.getId(), running.getId(), newReject.getId(), oldReject.getId());
		assertThat(rows.getFirst().actionRequired()).isTrue();
		assertThat(rows.getFirst().priority().rank()).isEqualTo(1);
		assertThat(rows.getFirst().priority().blockers()).extracting(LoanBlockerResponse::id)
			.containsExactly(running.getId(), late.getId());
		assertThat(rows).extracting(loan -> loan.priority() != null)
			.containsExactly(true, true, false, false, false, false);
		verify(loanRepository, times(1)).findActiveByAssetIds(any());

		assertThat(managerList(false, "PROGRAM").content()).extracting(AssetLoanResponse::id)
			.containsExactly(program.getId());
		assertThat(managerList(false, "PERSONAL").totalElements()).isEqualTo(5);
		assertThat(managerList(true, null).content()).extracting(AssetLoanResponse::id).containsExactly(late.getId());
	}

	@Test
	void plainMembersListOnlyTheirOwnLoansWithoutPriority() {
		mockMember(MEMBER_ID, MemberStatus.ACTIVE, AccessView.NONE);
		AssetLoan mine = pending(asset(1), 1, TODAY, TODAY);
		when(loanRepository.findFiltered(CLUB_ID, MEMBER_ID, AssetLoanStatus.WITHDRAWN, null)).thenReturn(List.of());
		when(loanRepository.findFiltered(CLUB_ID, MEMBER_ID, null, null)).thenReturn(List.of(mine));

		assertThat(loanService.list(CLUB_ID, MEMBER_ID, false, "WITHDRAWN", false, null, null, 0, 20).content())
			.isEmpty();
		AssetLoanResponse row = loanService.list(CLUB_ID, MEMBER_ID, false, null, false, null, null, 0, 20)
			.content().getFirst();

		assertThat(row.priority()).isNull();
		assertThat(row.incidentCount()).isZero();
		assertThat(row.allowedActions()).containsExactly("WITHDRAW");
		verify(loanRepository, never()).findActiveByAssetIds(any());
		verifyNoInteractions(incidentRepository);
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

		savesLoans();
		when(accountDirectory.namesOf(any()))
			.thenReturn(Map.of(MANAGER_ID, new PersonName(MANAGER_ID, "Nguyễn Anh")));
		AssetLoanResponse rejected = loanService.reject(
			CLUB_ID, loanId, MANAGER_ID, new LoanDecisionRequest(0L, "CLB cần dùng cho buổi sinh hoạt"));
		assertThat(rejected.status()).isEqualTo(AssetLoanStatus.REJECTED.name());
		verify(notices).rejected(loan);
	}

	private PageResponse<AssetLoanResponse> managerList(boolean overdue, String kind) {
		return loanService.list(CLUB_ID, MANAGER_ID, false, null, overdue, null, kind, 0, 20);
	}

	private static CreateLoanRequest request(int quantity, LocalDate borrowOn, LocalDate dueOn) {
		return new CreateLoanRequest(quantity, "Mượn tập văn nghệ cuối tuần", borrowOn, dueOn, null, null);
	}

	private static BusinessException refusal(ThrowingCallable call) {
		return catchThrowableOfType(BusinessException.class, call);
	}

	private static AssetLoan pending(Asset asset, int quantity, LocalDate borrowOn, LocalDate dueOn) {
		return loan(asset, quantity, borrowOn, dueOn, NOW);
	}

	private static AssetLoan onLoan(Asset asset, int quantity, LocalDate borrowOn, LocalDate dueOn) {
		AssetLoan loan = loan(asset, quantity, borrowOn, dueOn, NOW);
		loan.approve(MANAGER_ID, NOW);
		return loan;
	}

	private static AssetLoan rejected(Asset asset, Instant requestedAt) {
		AssetLoan loan = loan(asset, 1, TODAY, TODAY, requestedAt);
		loan.reject(MANAGER_ID, NOW, "CLB cần dùng");
		return loan;
	}

	private static AssetLoan loan(
			Asset asset, int quantity, LocalDate borrowOn, LocalDate dueOn, Instant requestedAt) {
		AssetLoan loan = AssetLoan.request(CLUB_ID, asset.getId(), asset.getName(), MEMBER_ID, "Lê Hà", quantity,
			"Biểu diễn cuối tuần", borrowOn, dueOn, requestedAt);
		ReflectionTestUtils.setField(loan, "id", UUID.randomUUID());
		return loan;
	}

	private void activeLoans(Asset asset, AssetLoan... loans) {
		when(loanRepository.findActiveByAssetIds(List.of(asset.getId()))).thenReturn(List.of(loans));
	}

	private void savesLoans() {
		when(loanRepository.saveAndFlush(any(AssetLoan.class))).thenAnswer(inv -> {
			AssetLoan loan = inv.getArgument(0);
			if (loan.getId() == null) {
				ReflectionTestUtils.setField(loan, "id", UUID.randomUUID());
			}
			return loan;
		});
	}

	private void stored(Asset asset, AssetLoan loan) {
		when(loanRepository.findByIdAndClubId(loan.getId(), CLUB_ID)).thenReturn(Optional.of(loan));
		when(assetRepository.findByIdAndClubIdForUpdate(asset.getId(), CLUB_ID)).thenReturn(Optional.of(asset));
	}

	private String lastHistorySummary() {
		ArgumentCaptor<AssetHistory> captor = ArgumentCaptor.forClass(AssetHistory.class);
		verify(historyRepository, atLeastOnce()).save(captor.capture());
		return captor.getValue().getSummary();
	}

	private void mockManagerAndBorrower() {
		mockMember(MANAGER_ID, MemberStatus.ACTIVE, MANAGER);
		mockMember(MEMBER_ID, MemberStatus.ACTIVE, AccessView.NONE);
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
		if (access != null) {
			Standings.given(clubAccess, CLUB_ID, accountId, status, access);
		}
	}

}
