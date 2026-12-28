package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.recruitment.dto.InterviewBookingRequest;
import com.clubee.server.modules.recruitment.dto.MyInterview;
import com.clubee.server.modules.recruitment.entity.InterviewBooking;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.entity.RecruitmentApplication;
import com.clubee.server.modules.recruitment.repository.InterviewBookingRepository;
import com.clubee.server.modules.recruitment.repository.InterviewSlotRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentApplicationRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class InterviewBookingService {
    private final RecruitmentRepository recruitments;
    private final RecruitmentApplicationRepository applications;
    private final InterviewSlotRepository slots;
    private final InterviewBookingRepository bookings;
    private final InterviewDesk desk;
    private final RecruitmentClubs clubs;
    private final MyApplicationLock mine;
    private final Clock clock;

    @Transactional(readOnly = true)
    public MyInterview view(UUID recruitmentId, UUID accountId) {
        var application = applications.findByRecruitmentIdAndAccountId(recruitmentId, accountId)
            .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND).withDetail("error.interview.noApplication"));
        return viewOf(application);
    }

    @Transactional
    public MyInterview book(UUID applicationId, UUID accountId, InterviewBookingRequest request) {
        var application = mine.acquire(applicationId, accountId);
        var slot = QueryParams.uuid(request.slotId()).flatMap(id -> slots.findByRecruitmentIdAndId(application.getRecruitmentId(), id))
            .orElseThrow(() -> new BusinessException(ErrorCode.SLOT_NOT_FOUND));
        var situation = desk.situationOf(application, recruitmentOf(application), clubs.of(application.getClubId()));
        situation.blocker().ifPresent(blocker -> {
            throw blocker.toException();
        });
        if (!slot.getRoundId().equals(situation.roundId())) throw new BusinessException(ErrorCode.NOT_IN_ROUND).withDetail("error.interview.otherRound");
        if (slot.cancelled()) throw new BusinessException(ErrorCode.SLOT_CANCELLED).withDetail("error.interview.chooseAnother");
        var current = situation.mine();
        if (current != null && current.slot().getId().equals(slot.getId())) return viewOf(application);
        var now = Instant.now(clock);
        if (slot.startedAt(now)) throw new BusinessException(ErrorCode.SLOT_STARTED);
        if (desk.bookingsOf(List.of(slot.getId())).getOrDefault(slot.getId(), List.of()).size() >= slot.getCapacity()) {
            throw new BusinessException(ErrorCode.SLOT_FULL);
        }
        if (current != null) desk.release(List.of(current.booking()), now);
        bookings.saveAndFlush(InterviewBooking.of(slot, applicationId, now));
        return viewOf(application);
    }

    @Transactional
    public MyInterview cancel(UUID applicationId, UUID accountId) {
        var application = mine.acquire(applicationId, accountId);
        var situation = desk.situationOf(application, recruitmentOf(application), clubs.of(application.getClubId()));
        situation.blocker().ifPresent(blocker -> {
            throw blocker.toException();
        });
        if (situation.mine() == null) throw new BusinessException(ErrorCode.NO_BOOKING);
        desk.release(List.of(situation.mine().booking()), Instant.now(clock));
        return viewOf(application);
    }

    private MyInterview viewOf(RecruitmentApplication application) {
        return desk.viewOf(application, recruitmentOf(application), clubs.of(application.getClubId()));
    }

    private Recruitment recruitmentOf(RecruitmentApplication application) {
        return recruitments.findByClubIdAndId(application.getClubId(), application.getRecruitmentId())
            .orElseThrow(() -> new BusinessException(ErrorCode.RECRUITMENT_NOT_FOUND));
    }
}
