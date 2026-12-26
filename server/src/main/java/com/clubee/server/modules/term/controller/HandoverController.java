package com.clubee.server.modules.term.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.term.dto.HandoverManagementResponse;
import com.clubee.server.modules.term.dto.HandoverManagementResponse.Candidate;
import com.clubee.server.modules.term.dto.SaveAppointmentsRequest;
import com.clubee.server.modules.term.dto.StartHandoverRequest;
import com.clubee.server.modules.term.service.HandoverService;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/clubs/{clubId}/handovers")
@RequiredArgsConstructor
public class HandoverController {
    private final HandoverService service;
    private final com.clubee.server.modules.term.service.HandoverReadService reader;
    private final com.clubee.server.modules.term.service.HandoverConfirmationService confirmations;
    private final com.clubee.server.modules.term.service.HandoverCompletionService completion;

    @PostMapping("/{id}/transitions")
    com.clubee.server.modules.term.dto.HandoverDetailResponse complete(@AuthenticationPrincipal CurrentUser user,
        @PathVariable UUID clubId, @PathVariable UUID id,
        @RequestBody com.clubee.server.modules.term.dto.CompleteHandoverRequest request) {
        return completion.complete(clubId, id, user.id(), request);
    }

    @GetMapping("/{id}/eventLeadCandidates")
    PageResponse<com.clubee.server.modules.account.api.PersonName> leadCandidates(@AuthenticationPrincipal CurrentUser user,
        @PathVariable UUID clubId, @PathVariable UUID id, @RequestParam(required = false) String q,
        @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        return confirmations.candidates(clubId, id, user.id(), q, page, size);
    }

    @PostMapping("/{id}/confirmations")
    com.clubee.server.modules.term.dto.HandoverDetailResponse confirm(@AuthenticationPrincipal CurrentUser user,
        @PathVariable UUID clubId, @PathVariable UUID id,
        @RequestBody com.clubee.server.modules.term.dto.HandoverConfirmationRequest request) {
        return confirmations.confirm(clubId, id, user.id(), request, false);
    }

    @PostMapping("/{id}/substitute-confirmations")
    com.clubee.server.modules.term.dto.HandoverDetailResponse substitute(@AuthenticationPrincipal CurrentUser user,
        @PathVariable UUID clubId, @PathVariable UUID id,
        @RequestBody com.clubee.server.modules.term.dto.HandoverConfirmationRequest request) {
        return confirmations.confirm(clubId, id, user.id(), request, true);
    }

    @GetMapping("/{id}")
    com.clubee.server.modules.term.dto.HandoverDetailResponse detail(@AuthenticationPrincipal CurrentUser user,
        @PathVariable UUID clubId, @PathVariable UUID id) {
        return reader.detail(clubId, id, user.id());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    HandoverManagementResponse start(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
        @Valid @RequestBody StartHandoverRequest request) {
        return service.start(clubId, user.id(), request);
    }

    @GetMapping("/{id}/appointments")
    HandoverManagementResponse appointments(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
        @PathVariable UUID id) {
        return service.appointments(clubId, id, user.id());
    }

    @GetMapping("/{id}/items")
    PageResponse<com.clubee.server.modules.term.dto.HandoverItemResponse> items(@AuthenticationPrincipal CurrentUser user,
        @PathVariable UUID clubId, @PathVariable UUID id, @RequestParam(required = false) String kind,
        @RequestParam(required = false) String status, @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "50") int size) {
        return reader.items(clubId, id, user.id(), kind, status, page, size);
    }

    @PutMapping("/{id}/appointments")
    HandoverManagementResponse save(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
        @PathVariable UUID id, @RequestBody SaveAppointmentsRequest request) {
        return service.save(clubId, id, user.id(), request);
    }

    @GetMapping("/{id}/appointmentCandidates")
    PageResponse<Candidate> candidates(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
        @PathVariable UUID id, @RequestParam(required = false) String q,
        @RequestParam(required = false) UUID departmentId, @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "50") int size) {
        return service.candidates(clubId, id, user.id(), q, departmentId, page, size);
    }
}
