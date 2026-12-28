package com.clubee.server.modules.recruitment.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.recruitment.dto.AdmissionResponseRequest;
import com.clubee.server.modules.recruitment.dto.InterviewBookingRequest;
import com.clubee.server.modules.recruitment.dto.MyApplication;
import com.clubee.server.modules.recruitment.dto.MyInterview;
import com.clubee.server.modules.recruitment.dto.OpenRecruitmentResponse;
import com.clubee.server.modules.recruitment.dto.PublicRecruitment;
import com.clubee.server.modules.recruitment.dto.SubmitApplicationRequest;
import com.clubee.server.modules.recruitment.dto.VersionRequest;
import com.clubee.server.modules.recruitment.service.AdmissionService;
import com.clubee.server.modules.recruitment.service.ApplicantService;
import com.clubee.server.modules.recruitment.service.InterviewBookingService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ApplicantController {
    private final ApplicantService service;
    private final InterviewBookingService interviews;
    private final AdmissionService admissions;

    @GetMapping("/recruitments/open")
    PageResponse<OpenRecruitmentResponse> open(@RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "0") int size) {
        return service.open(q, page, size);
    }

    @GetMapping("/recruitments/{recruitmentId}")
    PublicRecruitment view(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID recruitmentId) {
        return service.view(recruitmentId, user.id());
    }

    @PostMapping("/recruitments/{recruitmentId}/applications")
    @ResponseStatus(HttpStatus.CREATED)
    MyApplication submit(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID recruitmentId, @RequestBody SubmitApplicationRequest request) {
        return service.submit(recruitmentId, user.id(), request);
    }

    @GetMapping("/me/applications")
    List<MyApplication> mine(@AuthenticationPrincipal CurrentUser user) {
        return service.mine(user.id());
    }

    @PostMapping("/me/applications/{applicationId}/withdrawal")
    MyApplication withdraw(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID applicationId, @RequestBody VersionRequest request) {
        return service.withdraw(applicationId, user.id(), request);
    }

    @PostMapping("/me/applications/{applicationId}/response")
    MyApplication respond(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID applicationId, @RequestBody AdmissionResponseRequest request) {
        return admissions.respond(applicationId, user.id(), request);
    }

    @GetMapping("/recruitments/{recruitmentId}/interview-slots")
    MyInterview interview(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID recruitmentId) {
        return interviews.view(recruitmentId, user.id());
    }

    @PutMapping("/me/applications/{applicationId}/interview-booking")
    MyInterview book(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID applicationId, @RequestBody InterviewBookingRequest request) {
        return interviews.book(applicationId, user.id(), request);
    }

    @PostMapping("/me/applications/{applicationId}/interview-booking/cancellation")
    MyInterview cancelBooking(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID applicationId) {
        return interviews.cancel(applicationId, user.id());
    }
}
