package com.clubee.server.modules.account.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.account.dto.PresidencyTransferView;
import com.clubee.server.modules.account.dto.RequestPresidencyTransfer;
import com.clubee.server.modules.account.dto.CompletePresidencyTransfer;
import jakarta.validation.Valid;
import com.clubee.server.modules.account.service.PresidencyTransferService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class PresidencyTransferController {
	private final PresidencyTransferService service;
	@PostMapping("/clubs/{clubId}/presidency-transfer-requests")
	@ResponseStatus(HttpStatus.CREATED)
	PresidencyTransferView create(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId, @Valid @RequestBody RequestPresidencyTransfer body) {
		return service.create(user, clubId, body.reason());
	}
	@GetMapping("/admin/presidency-transfer-requests")
	List<PresidencyTransferView> list(@AuthenticationPrincipal CurrentUser user) { return service.list(user); }
	@GetMapping("/admin/presidency-transfer-requests/{requestId}/candidates")
	List<PresidencyTransferService.Candidate> candidates(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID requestId) {
		return service.candidates(user, requestId);
	}
	@PostMapping("/admin/presidency-transfer-requests/{requestId}/completion")
	PresidencyTransferView complete(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID requestId, @Valid @RequestBody CompletePresidencyTransfer body) {
		return service.complete(user, requestId, body.accountId());
	}
}
