package com.clubee.server.modules.recruitment.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.recruitment.dto.*;
import com.clubee.server.modules.recruitment.service.RecruitmentService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/clubs/{clubId}")
@RequiredArgsConstructor
public class RecruitmentController {
    private final RecruitmentService service;

    @GetMapping("/recruitments")
    PageResponse<RecruitmentSummary> list(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.list(clubId, user.id(), page, size);
    }

    @GetMapping("/recruitments/{recruitmentId}")
    RecruitmentResponse get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId, @PathVariable UUID recruitmentId) {
        return service.get(clubId, user.id(), recruitmentId);
    }

    @PostMapping("/recruitments")
    @ResponseStatus(HttpStatus.CREATED)
    RecruitmentResponse create(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId, @Valid @RequestBody RecruitmentRequest request) {
        return service.create(clubId, user.id(), request);
    }

    @PatchMapping("/recruitments/{recruitmentId}")
    RecruitmentResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId, @PathVariable UUID recruitmentId, @Valid @RequestBody RecruitmentRequest request) {
        return service.update(clubId, user.id(), recruitmentId, request);
    }

    @PostMapping("/recruitments/{recruitmentId}/transitions")
    RecruitmentResponse earlyClose(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId, @PathVariable UUID recruitmentId, @Valid @RequestBody EarlyClosureRequest request) {
        return service.earlyClose(clubId, user.id(), recruitmentId, request);
    }

    @GetMapping("/recruitment-judge-candidates")
    List<RecruitmentService.JudgeCandidate> candidates(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId, @RequestParam(required = false) String q) {
        return service.candidates(clubId, user.id(), q);
    }
}
