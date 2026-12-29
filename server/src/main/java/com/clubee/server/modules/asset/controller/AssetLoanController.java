package com.clubee.server.modules.asset.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.asset.dto.ApproveLoanRequest;
import com.clubee.server.modules.asset.dto.AssetLoanResponse;
import com.clubee.server.modules.asset.dto.AssetMemberOptionResponse;
import com.clubee.server.modules.asset.dto.CreateLoanRequest;
import com.clubee.server.modules.asset.dto.LoanDecisionRequest;
import com.clubee.server.modules.asset.dto.LoanProgramOptionResponse;
import com.clubee.server.modules.asset.dto.ReturnLoanRequest;
import com.clubee.server.modules.asset.dto.WithdrawLoanRequest;
import com.clubee.server.modules.asset.service.AssetLoanService;
import com.clubee.server.modules.asset.service.AssetOptionService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}")
@RequiredArgsConstructor
public class AssetLoanController {

	private final AssetLoanService loanService;

	private final AssetOptionService optionService;

	@GetMapping("/asset-custodian-candidates")
	List<AssetMemberOptionResponse> custodianCandidates(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@RequestParam(required = false) String q) {
		return optionService.custodianCandidates(clubId, user.id(), q);
	}

	@GetMapping("/asset-loan-programs")
	List<LoanProgramOptionResponse> loanPrograms(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId) {
		return optionService.loanPrograms(clubId, user.id());
	}

	@PostMapping("/assets/{assetId}/loans")
	@ResponseStatus(HttpStatus.CREATED)
	AssetLoanResponse requestLoan(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID assetId,
			@RequestBody CreateLoanRequest request) {
		return loanService.requestLoan(clubId, assetId, user.id(), request);
	}

	@GetMapping("/asset-loans")
	PageResponse<AssetLoanResponse> list(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@RequestParam(defaultValue = "false") boolean mine,
			@RequestParam(required = false) String status,
			@RequestParam(defaultValue = "false") boolean overdue,
			@RequestParam(required = false) UUID assetId,
			@RequestParam(required = false) String kind,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return loanService.list(clubId, user.id(), mine, status, overdue, assetId, kind, page, size);
	}

	@GetMapping("/asset-loans/{loanId}")
	AssetLoanResponse get(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID loanId) {
		return loanService.get(clubId, loanId, user.id());
	}

	@PostMapping("/asset-loans/{loanId}/approval")
	AssetLoanResponse approve(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID loanId,
			@RequestBody ApproveLoanRequest request) {
		return loanService.approve(clubId, loanId, user.id(), request);
	}

	@PostMapping("/asset-loans/{loanId}/withdrawal")
	AssetLoanResponse withdraw(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID loanId,
			@RequestBody WithdrawLoanRequest request) {
		return loanService.withdraw(clubId, loanId, user.id(), request);
	}

	@PostMapping("/asset-loans/{loanId}/rejection")
	AssetLoanResponse reject(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID loanId,
			@RequestBody LoanDecisionRequest request) {
		return loanService.reject(clubId, loanId, user.id(), request);
	}

	@PostMapping("/asset-loans/{loanId}/return")
	AssetLoanResponse receiveReturn(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID loanId,
			@RequestBody ReturnLoanRequest request) {
		return loanService.receiveReturn(clubId, loanId, user.id(), request);
	}

}
