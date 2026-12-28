package com.clubee.server.modules.recruitment.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.recruitment.dto.ApplicationDetail;
import com.clubee.server.modules.recruitment.dto.ApplicationFilter;
import com.clubee.server.modules.recruitment.dto.ApplicationSummary;
import com.clubee.server.modules.recruitment.dto.RoundResultRequest;
import com.clubee.server.modules.recruitment.service.ApplicationService;
import com.clubee.server.modules.recruitment.service.RoundReviewService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}/recruitments/{recruitmentId}/applications")
@RequiredArgsConstructor
public class ApplicationController {
    private final ApplicationService service;
    private final RoundReviewService reviews;

    @GetMapping
    PageResponse<ApplicationSummary> list(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId, @PathVariable UUID recruitmentId,
            @RequestParam(required = false) String status, @RequestParam(required = false) String departmentId,
            @RequestParam(required = false) String roundId, @RequestParam(required = false) String roundState,
            @RequestParam(required = false) String outcome, @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "0") int size) {
        return service.list(clubId, user.id(), recruitmentId, new ApplicationFilter(status, departmentId, roundId, roundState, outcome, q), page, size);
    }

    @GetMapping("/{applicationId}")
    ApplicationDetail get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId, @PathVariable UUID recruitmentId,
            @PathVariable UUID applicationId) {
        return service.get(clubId, user.id(), recruitmentId, applicationId);
    }

    @PutMapping("/{applicationId}/rounds/{roundId}")
    ApplicationDetail review(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId, @PathVariable UUID recruitmentId,
            @PathVariable UUID applicationId, @PathVariable UUID roundId, @RequestBody RoundResultRequest request) {
        return reviews.review(clubId, user.id(), recruitmentId, applicationId, roundId, request);
    }
}
