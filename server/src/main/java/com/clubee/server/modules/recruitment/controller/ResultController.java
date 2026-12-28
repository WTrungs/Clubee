package com.clubee.server.modules.recruitment.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.recruitment.dto.FinalizeRequest;
import com.clubee.server.modules.recruitment.dto.RecruitmentResponse;
import com.clubee.server.modules.recruitment.dto.ReserveCallRequest;
import com.clubee.server.modules.recruitment.dto.ResultProposal;
import com.clubee.server.modules.recruitment.dto.VersionRequest;
import com.clubee.server.modules.recruitment.service.ResultService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}/recruitments/{recruitmentId}")
@RequiredArgsConstructor
public class ResultController {
    private final ResultService service;

    @GetMapping("/result-proposal")
    ResultProposal proposal(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId, @PathVariable UUID recruitmentId) {
        return service.proposal(clubId, user.id(), recruitmentId);
    }

    @PostMapping("/finalization")
    RecruitmentResponse finalizeResults(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId, @PathVariable UUID recruitmentId,
            @RequestBody FinalizeRequest request) {
        return service.finalizeResults(clubId, user.id(), recruitmentId, request);
    }

    @PostMapping("/reserve-calls")
    RecruitmentResponse callReserve(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId, @PathVariable UUID recruitmentId,
            @RequestBody ReserveCallRequest request) {
        return service.callReserve(clubId, user.id(), recruitmentId, request);
    }

    @PostMapping("/closure")
    RecruitmentResponse close(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId, @PathVariable UUID recruitmentId,
            @RequestBody VersionRequest request) {
        return service.close(clubId, user.id(), recruitmentId, request);
    }
}
