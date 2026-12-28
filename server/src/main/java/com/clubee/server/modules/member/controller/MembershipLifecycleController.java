package com.clubee.server.modules.member.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.member.dto.MembershipRequests;
import com.clubee.server.modules.member.dto.MembershipResponses.*;
import com.clubee.server.modules.member.service.MembershipLifecycleService;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/clubs/{clubId}")
@RequiredArgsConstructor
class MembershipLifecycleController {
    private final MembershipLifecycleService service;

    @GetMapping("/my-membership")
    Mine mine(@PathVariable UUID clubId, @AuthenticationPrincipal CurrentUser user) {
        return service.mine(clubId, user.id());
    }

    @GetMapping("/members/{membershipId}")
    Detail detail(@PathVariable UUID clubId, @PathVariable UUID membershipId, @AuthenticationPrincipal CurrentUser user) {
        return service.detail(clubId, membershipId, user.id());
    }

    @PostMapping("/my-membership/leave-requests")
    @ResponseStatus(HttpStatus.CREATED)
    Mine request(@PathVariable UUID clubId, @AuthenticationPrincipal CurrentUser user, @Valid @RequestBody MembershipRequests.Reason body) {
        return service.request(clubId, user.id(), body.reason());
    }

    @PostMapping("/my-membership/leave-requests/{requestId}/withdrawal")
    Mine withdraw(@PathVariable UUID clubId, @PathVariable UUID requestId, @AuthenticationPrincipal CurrentUser user,
            @Valid @RequestBody MembershipRequests.Version body) {
        return service.withdraw(clubId, user.id(), requestId, body.version());
    }

    @GetMapping("/leave-requests")
    PageResponse<Leave> list(@PathVariable UUID clubId, @AuthenticationPrincipal CurrentUser user,
            @RequestParam(defaultValue = "PENDING") String status, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.list(clubId, user.id(), status, page, size);
    }

    @PostMapping("/leave-requests/{requestId}/decision")
    Leave decide(@PathVariable UUID clubId, @PathVariable UUID requestId, @AuthenticationPrincipal CurrentUser user,
            @Valid @RequestBody MembershipRequests.Decision body) {
        return service.decide(clubId, user.id(), requestId, body);
    }

    @PostMapping("/members/{membershipId}/transitions")
    Detail transition(@PathVariable UUID clubId, @PathVariable UUID membershipId, @AuthenticationPrincipal CurrentUser user,
            @Valid @RequestBody MembershipRequests.Transition body) {
        return service.transition(clubId, membershipId, user.id(), body);
    }

    @PostMapping("/my-membership/transitions")
    Mine transitionMine(@PathVariable UUID clubId, @AuthenticationPrincipal CurrentUser user,
            @Valid @RequestBody MembershipRequests.Transition body) {
        return service.returnMine(clubId, user.id(), body);
    }
}
