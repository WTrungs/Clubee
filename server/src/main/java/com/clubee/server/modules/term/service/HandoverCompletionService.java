package com.clubee.server.modules.term.service;

import com.clubee.server.common.exception.*;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.term.api.*;
import com.clubee.server.modules.term.dto.*;
import com.clubee.server.modules.term.repository.*;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class HandoverCompletionService {
    private final HandoverService service;
    private final HandoverReadService reader;
    private final HandoverCatalogue catalogue;
    private final HandoverCompletionPolicy policy;
    private final ObjectProvider<HandoverCompletionContext> context;
    private final ObjectProvider<HandoverLeadTransfer> leads;
    private final TermRepository terms;
    private final HandoverRepository handovers;
    private final ClubMutationLock locks;
    private final AccountDirectory accounts;
    private final MembershipQuery memberships;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final TermHistoryService history;

    @Transactional
    public HandoverDetailResponse complete(UUID clubId, UUID id, UUID actorId, CompleteHandoverRequest request) {
        locks.acquire(clubId);
        service.requirePermission(clubId, actorId, "TERM-05");
        var handover = service.find(clubId, id);
        var body = request == null ? null : request.body();
        if (body == null || !body.isObject() || !body.path("action").isString() || !"COMPLETE".equals(body.path("action").stringValue())) throw new BusinessException(ErrorCode.VALIDATION);
        var version = body.path("version");
        if (!version.isIntegralNumber() || !version.canConvertToLong() || version.longValue() < 0) throw new BusinessException(ErrorCode.VALIDATION)
            .withFieldError("version", "validation.version.required");
        if (version.longValue() != handover.getVersion()) throw new BusinessException(ErrorCode.VERSION_CONFLICT);
        if (!"OPEN".equals(handover.getStatus())) throw new BusinessException(ErrorCode.HANDOVER_CLOSED);
        var from = service.term(clubId, handover.getFromTermId());
        var to = service.term(clubId, handover.getToTermId());
        var stored = catalogue.sync(handover, HandoverService.view(from));
        if (version.longValue() != handover.getVersion()) throw new BusinessException(ErrorCode.VERSION_CONFLICT);
        var evaluation = policy.evaluate(handover, stored, actorId);
        if (!evaluation.blockers().isEmpty()) throw new BusinessException(ErrorCode.HANDOVER_BLOCKED)
            .withErrors(evaluation.blockers().stream().map(message -> new FieldErrorDetail("blockers", message)).toList());
        var today = LocalDate.now(clock);
        context.getObject().finishPositions(HandoverService.view(from), actorId, today);
        from.closeAfterHandover(today.minusDays(1));
        terms.saveAndFlush(from);
        history.capture(HandoverService.view(from));
        to.activateAfterHandover(today);
        terms.saveAndFlush(to);
        context.getObject().apply(HandoverService.view(to), evaluation.plan(), evaluation.appointments(), actorId);
        var replaced = new ArrayList<HandoverCompleted.Lead>();
        for (var item : stored) {
            var decision = item.getConfirmation() == null ? null : item.getConfirmation().eventLead();
            if (!"CONFIRMED".equals(item.getStatus()) || decision == null || !"REPLACE".equals(decision.action())) continue;
            var previous = item.getPayload().event().lead();
            leads.getObject().replace(clubId, item.getRefId(), previous == null ? null : previous.id(), decision.person().id(), actorId);
            replaced.add(new HandoverCompleted.Lead(item.getRefId(), previous == null ? null : previous.id(), decision.person().id()));
        }
        var actor = accounts.namesOf(List.of(actorId)).getOrDefault(actorId, new PersonName(actorId, "Không xác định tên tại thời điểm ghi nhận"));
        handover.complete(actor, Instant.now(clock));
        handovers.saveAndFlush(handover);
        events.publishEvent(new HandoverChanged(clubId, id, actorId, to.getName(), "HANDOVER_COMPLETE",
            Map.of("status", "OPEN"), Map.of("status", "COMPLETED", "fromTermId", from.getId(), "toTermId", to.getId(),
                "departmentPlan", evaluation.plan(), "appointments", evaluation.appointments(), "leadReplacements", replaced), List.of()));
        events.publishEvent(new HandoverCompleted(clubId, to.getId(), actorId, to.getName(),
            memberships.findRosterByClub(clubId).stream().map(row -> row.accountId()).distinct().toList(),
            handover.getAppointments().stream().map(row -> row.userId()).distinct().toList(), List.copyOf(replaced)));
        terms.flush();
        return reader.response(handover, stored, actorId);
    }
}
