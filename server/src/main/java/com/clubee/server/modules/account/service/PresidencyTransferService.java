package com.clubee.server.modules.account.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.account.api.ClubGovernance;
import com.clubee.server.modules.account.api.PresidencyMemberships;
import com.clubee.server.modules.account.api.PresidencyNotice;
import com.clubee.server.modules.account.api.PresidencyClubAccess;
import com.clubee.server.modules.account.dto.PresidencyTransferView;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.entity.AccountStatus;
import com.clubee.server.modules.account.entity.AccountType;
import com.clubee.server.modules.account.entity.PresidencyTransferRequest;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.account.repository.PresidencyTransferRequestRepository;
import java.time.Clock;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PresidencyTransferService {
	private final PresidencyTransferRequestRepository requests;
	private final AccountRepository accounts;
	private final PresidencyMemberships memberships;
	private final PresidencyNotice notices;
	private final ClubGovernance governance;
	private final ClubMutationLock locks;
	private final Clock clock;
	private final PresidencyClubAccess clubs;

	public record Candidate(UUID accountId, String fullName) { }

	@Transactional
	public PresidencyTransferView create(CurrentUser user, UUID clubId, String reason) {
		if (user == null) throw new BusinessException(ErrorCode.UNAUTHENTICATED);
		if (!"USER".equals(user.accountType())) throw new BusinessException(ErrorCode.ADMIN_ACCOUNT);
		String value = reason == null ? "" : reason.strip();
		if (value.length() < 5 || value.length() > 500) throw new BusinessException(ErrorCode.VALIDATION).withFieldError("reason", "error.admin.reason.invalid");
		locks.acquire(clubId);
		clubs.requireWritable(clubId);
		if (!memberships.isOfficial(clubId, user.id())) throw new BusinessException(ErrorCode.PRESIDENCY_OFFICIAL_REQUIRED);
		eligible(clubId);
		return PresidencyTransferView.from(requests.saveAndFlush(PresidencyTransferRequest.pending(clubId, user.id(), value)));
	}

	@Transactional(readOnly = true)
	public List<PresidencyTransferView> list(CurrentUser user) {
		requireAdmin(user);
		return requests.findByStatusOrderByCreatedAtAsc("PENDING").stream().map(PresidencyTransferView::from).toList();
	}

	@Transactional(readOnly = true)
	public List<Candidate> candidates(CurrentUser user, UUID requestId) {
		requireAdmin(user);
		var request = pending(requestId);
		return accounts.findByIdIn(memberships.officialAccounts(request.getClubId())).stream()
			.map(account -> new Candidate(account.getId(), account.getFullName())).sorted(Comparator.comparing(Candidate::fullName)).toList();
	}

	@Transactional
	public PresidencyTransferView complete(CurrentUser user, UUID requestId, UUID candidateId) {
		requireAdmin(user);
		UUID clubId = requests.findClubId(requestId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
		locks.acquire(clubId);
		clubs.requireWritable(clubId);
		var request = requests.findForUpdateById(requestId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
		if (!"PENDING".equals(request.getStatus())) throw new BusinessException(ErrorCode.VERSION_CONFLICT);
		if (candidateId == null || !memberships.isOfficial(request.getClubId(), candidateId)
				|| !memberships.isOfficial(request.getClubId(), request.getRequestedBy())) throw new BusinessException(ErrorCode.PRESIDENCY_OFFICIAL_REQUIRED);
		var state = eligible(request.getClubId());
		governance.forceTransfer(request.getClubId(), new ClubGovernance.TransferCommand(user.id(), candidateId,
			state.termId(), state.president(), request.getReason()));
		request.complete(user.id(), candidateId, clock.instant());
		requests.saveAndFlush(request);
		notices.transferred(request.getClubId(), candidateId, memberships.clubAccounts(request.getClubId()));
		return PresidencyTransferView.from(request);
	}

	private ClubGovernance.State eligible(UUID clubId) {
		var state = governance.findHolders(clubId);
		if (state.status() != ClubGovernance.Status.RESOLVED || state.holders().isEmpty()) throw new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT);
		var threshold = clock.instant().minus(Duration.ofDays(30));
		for (var holder : state.holders().stream().sorted(Comparator.comparing(ClubGovernance.Holder::accountId)).toList()) {
			Account account = accounts.findForUpdateById(holder.accountId()).orElseThrow(() -> new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT));
			var last = account.getLastLoginAt() == null ? account.getCreatedAt() : account.getLastLoginAt();
			if (last == null) throw new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT);
			if (!last.isBefore(threshold)) throw new BusinessException(ErrorCode.PRESIDENCY_TRANSFER_TOO_EARLY);
		}
		return state;
	}

	private PresidencyTransferRequest pending(UUID id) {
		var request = requests.findById(id).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
		if (!"PENDING".equals(request.getStatus())) throw new BusinessException(ErrorCode.NOT_FOUND);
		return request;
	}

	private void requireAdmin(CurrentUser user) {
		if (user == null || !"ADMIN".equals(user.accountType()) || accounts.findById(user.id())
			.filter(account -> account.getAccountType() == AccountType.ADMIN && account.getStatus() == AccountStatus.ACTIVE).isEmpty()) {
			throw new BusinessException(ErrorCode.ADMIN_ONLY);
		}
	}
}
