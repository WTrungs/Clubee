package com.clubee.server.modules.recruitment.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.recruitment.dto.ApplicationScorecards;
import com.clubee.server.modules.recruitment.dto.ConflictDeclarationRequest;
import com.clubee.server.modules.recruitment.dto.JudgingBoard;
import com.clubee.server.modules.recruitment.dto.ScorecardRequest;
import com.clubee.server.modules.recruitment.dto.ScorecardView;
import com.clubee.server.modules.recruitment.service.JudgingService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}/recruitments/{recruitmentId}")
@RequiredArgsConstructor
public class JudgingController {
    private final JudgingService service;

    @GetMapping("/judging")
    JudgingBoard board(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId, @PathVariable UUID recruitmentId) {
        return service.board(clubId, user.id(), recruitmentId);
    }

    @GetMapping("/applications/{applicationId}/scorecards")
    ApplicationScorecards cards(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId, @PathVariable UUID recruitmentId,
            @PathVariable UUID applicationId) {
        return service.cards(clubId, user.id(), recruitmentId, applicationId);
    }

    @PutMapping("/applications/{applicationId}/rounds/{roundId}/conflict-declaration")
    ScorecardView declare(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId, @PathVariable UUID recruitmentId,
            @PathVariable UUID applicationId, @PathVariable UUID roundId, @RequestBody ConflictDeclarationRequest request) {
        return service.declare(clubId, user.id(), recruitmentId, applicationId, roundId, request);
    }

    @PutMapping("/applications/{applicationId}/rounds/{roundId}/my-scorecard")
    ScorecardView submit(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId, @PathVariable UUID recruitmentId,
            @PathVariable UUID applicationId, @PathVariable UUID roundId, @RequestBody ScorecardRequest request) {
        return service.submit(clubId, user.id(), recruitmentId, applicationId, roundId, request);
    }
}
