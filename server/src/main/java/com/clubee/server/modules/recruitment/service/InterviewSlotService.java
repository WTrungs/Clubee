package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.recruitment.dto.InterviewSlotRequest;
import com.clubee.server.modules.recruitment.dto.InterviewSlotView;
import com.clubee.server.modules.recruitment.dto.RecruitmentRequest;
import com.clubee.server.modules.recruitment.dto.VersionRequest;
import com.clubee.server.modules.recruitment.entity.InterviewBooking;
import com.clubee.server.modules.recruitment.entity.InterviewSlot;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.entity.RecruitmentApplication;
import com.clubee.server.modules.recruitment.entity.RecruitmentJudge;
import com.clubee.server.modules.recruitment.repository.InterviewSlotRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentApplicationRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentRepository;
import java.math.BigDecimal;
import java.text.Collator;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class InterviewSlotService {
    private static final String MANAGE = "error.recruitment.forbidden.interviews";

    private final RecruitmentRepository recruitments;
    private final RecruitmentApplicationRepository applications;
    private final InterviewSlotRepository slots;
    private final InterviewDesk desk;
    private final RecruitmentConfigurations configurations;
    private final ApplicationProgressReader progress;
    private final RecruitmentViews views;
    private final RecruitmentNotices notices;
    private final AccountDirectory accounts;
    private final RecruitmentGate gate;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<InterviewSlotView> list(UUID clubId, UUID actorId, UUID recruitmentId, String roundId) {
        gate.read(clubId, actorId, Permission.REC_05, MANAGE);
        var recruitment = recruitmentOf(clubId, recruitmentId);
        var round = roundId == null || roundId.isBlank() ? null : roundOf(recruitment, roundId, ErrorCode.VALIDATION, "error.interview.filter.round").id();
        var rows = slots.findByRecruitmentIdOrderByStartsAtAscIdAsc(recruitmentId).stream()
            .filter(slot -> round == null || slot.getRoundId().equals(round)).sorted(Comparator.comparing(InterviewSlot::cancelled)).toList();
        return viewsOf(recruitment, rows);
    }

    @Transactional
    public InterviewSlotView create(UUID clubId, UUID actorId, UUID recruitmentId, InterviewSlotRequest request) {
        gate.write(clubId, actorId, Permission.REC_05, MANAGE);
        var recruitment = recruitmentOf(clubId, recruitmentId);
        requireUndecided(recruitment);
        var round = roundOf(recruitment, request.roundId(), ErrorCode.ROUND_NOT_FOUND, "error.ROUND_NOT_FOUND");
        var form = parse(request, recruitment, null);
        var slot = slots.saveAndFlush(InterviewSlot.create(recruitment, round.id(), actorId)
            .arrange(form.startsAt(), form.endsAt(), form.location(), form.capacity(), judgesOf(form, List.of())));
        notices.slotOpened(recruitment, slot, waitingFor(recruitment, round.id()), actorId);
        return viewsOf(recruitment, List.of(slot)).getFirst();
    }

    @Transactional
    public InterviewSlotView update(UUID clubId, UUID actorId, UUID recruitmentId, UUID slotId, InterviewSlotRequest request) {
        gate.write(clubId, actorId, Permission.REC_05, MANAGE);
        var recruitment = recruitments.findByClubIdAndId(clubId, recruitmentId).orElseThrow(InterviewSlotService::slotNotFound);
        var slot = slotOf(recruitmentId, slotId);
        RecruitmentGate.requireVersion(request.version(), slot.getVersion(), "error.interview.version");
        requireUndecided(recruitment);
        if (slot.cancelled()) throw new BusinessException(ErrorCode.SLOT_CANCELLED);
        if (slot.startedAt(Instant.now(clock))) throw new BusinessException(ErrorCode.SLOT_STARTED).withDetail("error.interview.editStarted");
        var booked = desk.bookingsOf(List.of(slotId)).getOrDefault(slotId, List.of());
        if (request.capacity() != null && request.capacity().compareTo(BigDecimal.valueOf(booked.size())) < 0) {
            throw new BusinessException(ErrorCode.CAPACITY_BELOW_BOOKED, booked.size());
        }
        var form = parse(request, recruitment, slot);
        boolean moved = !form.startsAt().equals(slot.getStartsAt()) || !form.endsAt().equals(slot.getEndsAt()) || !form.location().equals(slot.getLocation());
        slots.saveAndFlush(slot.arrange(form.startsAt(), form.endsAt(), form.location(), form.capacity(), judgesOf(form, slot.getJudges())));
        if (moved) notices.slotMoved(recruitment, slot, applicantsOf(booked), actorId);
        return viewsOf(recruitment, List.of(slot)).getFirst();
    }

    @Transactional
    public InterviewSlotView cancel(UUID clubId, UUID actorId, UUID recruitmentId, UUID slotId, VersionRequest request) {
        gate.write(clubId, actorId, Permission.REC_05, MANAGE);
        var recruitment = recruitments.findByClubIdAndId(clubId, recruitmentId).orElseThrow(InterviewSlotService::slotNotFound);
        var slot = slotOf(recruitmentId, slotId);
        RecruitmentGate.requireVersion(request.version(), slot.getVersion(), "error.interview.version");
        requireUndecided(recruitment);
        if (slot.cancelled()) throw new BusinessException(ErrorCode.SLOT_CANCELLED);
        var now = Instant.now(clock);
        var booked = desk.bookingsOf(List.of(slotId)).getOrDefault(slotId, List.of());
        desk.release(booked, now);
        slot.cancel(now);
        slots.saveAndFlush(slot);
        notices.slotCancelled(recruitment, slot, applicantsOf(booked), actorId);
        return viewsOf(recruitment, List.of(slot)).getFirst();
    }

    private InterviewForm parse(InterviewSlotRequest request, Recruitment recruitment, InterviewSlot current) {
        var allowed = views.activeJudges(recruitment).stream().map(RecruitmentJudge::getAccountId).collect(Collectors.toSet());
        if (current != null) current.getJudges().forEach(judge -> allowed.add(judge.id()));
        var form = InterviewForm.parse(request, current == null ? null : current.getStartsAt(), allowed, Instant.now(clock));
        if (!form.errors().isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.interview.validation").withErrors(form.errors());
        }
        return form;
    }

    private List<PersonName> judgesOf(InterviewForm form, List<PersonName> kept) {
        var names = new LinkedHashMap<>(accounts.namesOf(form.judgeIds()));
        kept.forEach(judge -> names.put(judge.id(), judge));
        return form.judgeIds().stream().map(id -> RecruitmentViews.personIn(names, id)).toList();
    }

    private Collection<UUID> waitingFor(Recruitment recruitment, UUID roundId) {
        var rows = applications.findByClubIdAndRecruitmentIdOrderBySubmittedAtAscIdAsc(recruitment.getClubId(), recruitment.getId());
        var waiting = progress.of(rows, configurations.of(recruitment)).stream().filter(rounds -> roundId.equals(rounds.currentRoundId()))
            .map(ApplicationProgress::application).toList();
        var booked = desk.refsOf(recruitment, waiting.stream().map(RecruitmentApplication::getId).toList());
        return waiting.stream().filter(row -> booked.getOrDefault(row.getId(), List.of()).stream().noneMatch(ref -> ref.roundId().equals(roundId)))
            .map(RecruitmentApplication::getAccountId).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private List<UUID> applicantsOf(List<InterviewBooking> booked) {
        var people = applicationsOf(booked);
        return booked.stream().map(booking -> people.get(booking.getApplicationId()).getAccountId()).toList();
    }

    private Map<UUID, RecruitmentApplication> applicationsOf(List<InterviewBooking> booked) {
        return booked.isEmpty() ? Map.of() : applications.findByIdIn(booked.stream().map(InterviewBooking::getApplicationId).toList()).stream()
            .collect(Collectors.toMap(RecruitmentApplication::getId, Function.identity()));
    }

    private List<InterviewSlotView> viewsOf(Recruitment recruitment, List<InterviewSlot> rows) {
        var now = Instant.now(clock);
        boolean decided = recruitment.statusAt(now).decided();
        var configuration = configurations.of(recruitment);
        var booked = desk.bookingsOf(rows.stream().map(InterviewSlot::getId).toList());
        var people = applicationsOf(booked.values().stream().flatMap(List::stream).toList());
        return rows.stream().map(slot -> viewOf(slot, configuration.roundName(slot.getRoundId()), booked.getOrDefault(slot.getId(), List.of()), people,
            actionsOf(slot, decided, now))).toList();
    }

    private static InterviewSlotView viewOf(InterviewSlot slot, String roundName, List<InterviewBooking> booked,
            Map<UUID, RecruitmentApplication> people, List<String> actions) {
        var bookings = booked.stream().map(booking -> {
            var application = people.get(booking.getApplicationId());
            return new InterviewSlotView.Booking(application.getId(), new PersonName(application.getAccountId(), application.getApplicantName()), booking.getBookedAt());
        }).sorted(Comparator.comparing((InterviewSlotView.Booking booking) -> booking.applicant().fullName(), Collator.getInstance(Locale.of("vi")))).toList();
        return new InterviewSlotView(slot.getId(), slot.getRoundId(), roundName, slot.getStartsAt(), slot.getEndsAt(), slot.getLocation(),
            slot.getCapacity(), booked.size(), slot.getJudges(), slot.cancelled() ? "CANCELLED" : "ACTIVE", bookings, actions, slot.getVersion());
    }

    private static List<String> actionsOf(InterviewSlot slot, boolean decided, Instant now) {
        if (decided || slot.cancelled()) return List.of();
        return slot.startedAt(now) ? List.of("CANCEL") : List.of("EDIT", "CANCEL");
    }

    private RecruitmentRequest.Round roundOf(Recruitment recruitment, String roundId, ErrorCode code, String detailKey) {
        return QueryParams.uuid(roundId).flatMap(id -> configurations.of(recruitment).rounds().stream().filter(round -> round.id().equals(id)).findFirst())
            .orElseThrow(() -> new BusinessException(code).withDetail(detailKey));
    }

    private void requireUndecided(Recruitment recruitment) {
        if (recruitment.statusAt(Instant.now(clock)).decided()) {
            throw new BusinessException(ErrorCode.RECRUITMENT_FINALIZED).withDetail("error.interview.finalized");
        }
    }

    private Recruitment recruitmentOf(UUID clubId, UUID recruitmentId) {
        return recruitments.findByClubIdAndId(clubId, recruitmentId).orElseThrow(() -> new BusinessException(ErrorCode.RECRUITMENT_NOT_FOUND));
    }

    private InterviewSlot slotOf(UUID recruitmentId, UUID slotId) {
        return slots.findByRecruitmentIdAndId(recruitmentId, slotId).orElseThrow(InterviewSlotService::slotNotFound);
    }

    private static BusinessException slotNotFound() {
        return new BusinessException(ErrorCode.SLOT_NOT_FOUND);
    }
}
