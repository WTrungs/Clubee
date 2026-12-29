package com.clubee.server.modules.finance.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.finance.dto.CreateTransactionRequest;
import com.clubee.server.modules.finance.dto.TransactionDetailResponse;
import com.clubee.server.modules.finance.dto.TransactionSummaryResponse;
import com.clubee.server.modules.finance.dto.TransactionTransitionRequest;
import com.clubee.server.modules.finance.service.TransactionFilter;
import com.clubee.server.modules.finance.service.TransactionService;
import com.clubee.server.modules.finance.service.TransactionTransitions;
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
@RequestMapping("/clubs/{clubId}/transactions")
@RequiredArgsConstructor
public class TransactionController {

	private final TransactionService transactionService;

	private final TransactionTransitions transactionTransitions;

	@GetMapping
	PageResponse<TransactionSummaryResponse> list(@AuthenticationPrincipal CurrentUser user,
		@PathVariable UUID clubId, @RequestParam(required = false) String fundId,
		@RequestParam(name = "status", required = false) List<String> statuses,
		@RequestParam(name = "type", required = false) List<String> types,
		@RequestParam(required = false) String category, @RequestParam(required = false) String from,
		@RequestParam(required = false) String to, @RequestParam(required = false) String q,
		@RequestParam(defaultValue = "false") boolean mine, @RequestParam(defaultValue = "0") int page,
		@RequestParam(defaultValue = "20") int size) {
		TransactionFilter filter = new TransactionFilter(fundId, statuses, types, category, from, to, q, mine);
		return transactionService.list(clubId, user.id(), filter, page, size);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	TransactionDetailResponse create(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestBody CreateTransactionRequest request) {
		return transactionService.create(clubId, user.id(), request);
	}

	@GetMapping("/{transactionId}")
	TransactionDetailResponse get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID transactionId, @RequestParam(required = false) String fundId) {
		return transactionService.get(clubId, transactionId, user.id(), fundId);
	}

	@PostMapping("/{transactionId}/transitions")
	TransactionDetailResponse transition(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID transactionId, @RequestBody TransactionTransitionRequest request) {
		return transactionTransitions.transition(clubId, transactionId, user.id(), request);
	}

}
