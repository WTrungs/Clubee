package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.exception.ProblemFactory;
import com.clubee.server.modules.club.api.ClubMembershipPolicy;
import com.clubee.server.modules.recruitment.dto.InterviewBookingRef;
import com.clubee.server.modules.recruitment.dto.MyInterview;
import com.clubee.server.modules.recruitment.dto.RecruitmentConfiguration;
import com.clubee.server.modules.recruitment.dto.RecruitmentRequest;
import com.clubee.server.modules.recruitment.entity.InterviewBooking;
import com.clubee.server.modules.recruitment.entity.InterviewSlot;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.entity.RecruitmentApplication;
import com.clubee.server.modules.recruitment.repository.InterviewBookingRepository;
import com.clubee.server.modules.recruitment.repository.InterviewSlotRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class InterviewDesk {
    private final InterviewSlotRepository slots;
    private final InterviewBookingRepository bookings;
    private final RecruitmentConfigurations configurations;
    private final ApplicationProgressReader progress;
    private final ProblemFactory problems;
    private final Clock clock;

    record Booked(InterviewBooking booking, InterviewSlot slot) {
    }

    record Situation(UUID roundId, Booked mine, Optional<BookingBlocker> blocker) {
    }

    Situation situationOf(RecruitmentApplication application, Recruitment recruitment, ClubMembershipPolicy club) {
        var now = Instant.now(clock);
        var roundId = progress.of(application, configurations.of(recruitment)).currentRoundId();
        var mine = roundId == null ? null : bookedOf(List.of(application.getId())).stream()
            .filter(booked -> booked.slot().getRoundId().equals(roundId)).findFirst().orElse(null);
        return new Situation(roundId, mine,
            BookingBlocker.of(club.dissolved(), recruitment.statusAt(now), roundId, mine == null ? null : mine.slot(), now));
    }

    MyInterview viewOf(RecruitmentApplication application, Recruitment recruitment, ClubMembershipPolicy club) {
        var situation = situationOf(application, recruitment, club);
        var mine = situation.mine() == null ? null : situation.mine().slot();
        var options = situation.roundId() == null ? List.<MyInterview.Option>of() : optionsOf(recruitment.getId(), situation.roundId(), mine);
        var configuration = configurations.of(recruitment);
        var round = configuration.rounds().stream().filter(candidate -> candidate.id().equals(situation.roundId())).findFirst()
            .map(found -> new RecruitmentRequest.Round(found.id(), found.name())).orElse(null);
        boolean nothingToChoose = options.isEmpty() && mine == null;
        return new MyInterview(application.getId(), round, options, mine == null ? null : refOf(mine, configuration),
            situation.blocker().isEmpty() && !options.isEmpty(),
            nothingToChoose ? null : situation.blocker().map(blocker -> problems.message(blocker.messageKey())).orElse(null));
    }

    Map<UUID, List<InterviewBookingRef>> refsOf(Recruitment recruitment, Collection<UUID> applicationIds) {
        var configuration = configurations.of(recruitment);
        return bookedOf(applicationIds).stream().sorted(Comparator.comparing(booked -> booked.slot().getStartsAt()))
            .collect(Collectors.groupingBy(booked -> booked.booking().getApplicationId(),
                Collectors.mapping(booked -> refOf(booked.slot(), configuration), Collectors.toList())));
    }

    Map<UUID, List<InterviewBooking>> bookingsOf(Collection<UUID> slotIds) {
        return slotIds.isEmpty() ? Map.of() : bookings.findBySlotIdInAndReleasedAtIsNull(slotIds).stream()
            .collect(Collectors.groupingBy(InterviewBooking::getSlotId));
    }

    void release(Collection<InterviewBooking> live, Instant at) {
        for (var booking : live) {
            booking.release(at);
            bookings.saveAndFlush(booking);
        }
    }

    void releaseAll(RecruitmentApplication application, Instant at) {
        release(bookings.findByApplicationIdInAndReleasedAtIsNull(List.of(application.getId())), at);
    }

    private List<Booked> bookedOf(Collection<UUID> applicationIds) {
        if (applicationIds.isEmpty()) return List.of();
        var live = bookings.findByApplicationIdInAndReleasedAtIsNull(applicationIds);
        if (live.isEmpty()) return List.of();
        var bySlot = slots.findByIdIn(live.stream().map(InterviewBooking::getSlotId).distinct().toList()).stream()
            .collect(Collectors.toMap(InterviewSlot::getId, Function.identity()));
        return live.stream().map(booking -> new Booked(booking, bySlot.get(booking.getSlotId()))).toList();
    }

    private List<MyInterview.Option> optionsOf(UUID recruitmentId, UUID roundId, InterviewSlot mine) {
        var now = Instant.now(clock);
        var active = slots.findByRecruitmentIdAndRoundIdAndCancelledAtIsNullOrderByStartsAtAscIdAsc(recruitmentId, roundId);
        var taken = bookingsOf(active.stream().map(InterviewSlot::getId).toList());
        return active.stream().map(slot -> {
            int left = Math.max(slot.getCapacity() - taken.getOrDefault(slot.getId(), List.of()).size(), 0);
            return new MyInterview.Option(slot.getId(), slot.getStartsAt(), slot.getEndsAt(), slot.getLocation(), left, left == 0, slot.startedAt(now),
                mine != null && mine.getId().equals(slot.getId()));
        }).toList();
    }

    private static InterviewBookingRef refOf(InterviewSlot slot, RecruitmentConfiguration configuration) {
        return new InterviewBookingRef(slot.getRoundId(), configuration.roundName(slot.getRoundId()), slot.getId(), slot.getStartsAt(), slot.getEndsAt(), slot.getLocation());
    }
}
