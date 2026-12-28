package com.clubee.server.modules.recruitment.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.recruitment.dto.InterviewSlotRequest;
import com.clubee.server.modules.recruitment.dto.InterviewSlotView;
import com.clubee.server.modules.recruitment.dto.VersionRequest;
import com.clubee.server.modules.recruitment.service.InterviewSlotService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}/recruitments/{recruitmentId}/interview-slots")
@RequiredArgsConstructor
public class InterviewSlotController {
    private final InterviewSlotService service;

    @GetMapping
    List<InterviewSlotView> list(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId, @PathVariable UUID recruitmentId,
            @RequestParam(required = false) String roundId) {
        return service.list(clubId, user.id(), recruitmentId, roundId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    InterviewSlotView create(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId, @PathVariable UUID recruitmentId,
            @RequestBody InterviewSlotRequest request) {
        return service.create(clubId, user.id(), recruitmentId, request);
    }

    @PatchMapping("/{slotId}")
    InterviewSlotView update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId, @PathVariable UUID recruitmentId,
            @PathVariable UUID slotId, @RequestBody InterviewSlotRequest request) {
        return service.update(clubId, user.id(), recruitmentId, slotId, request);
    }

    @PostMapping("/{slotId}/cancellation")
    InterviewSlotView cancel(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId, @PathVariable UUID recruitmentId,
            @PathVariable UUID slotId, @RequestBody VersionRequest request) {
        return service.cancel(clubId, user.id(), recruitmentId, slotId, request);
    }
}
