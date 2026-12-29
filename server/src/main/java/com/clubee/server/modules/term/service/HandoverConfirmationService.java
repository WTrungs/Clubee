package com.clubee.server.modules.term.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.modules.term.api.HandoverItemsConfirmed;
import com.clubee.server.modules.term.dto.HandoverConfirmationRequest;
import com.clubee.server.modules.term.dto.HandoverDetailResponse;
import com.clubee.server.modules.term.entity.HandoverItem;
import com.clubee.server.modules.term.entity.HandoverItem.LeadDecision;
import com.clubee.server.modules.term.repository.HandoverItemRepository;
import com.clubee.server.modules.term.repository.HandoverRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

@Service
@RequiredArgsConstructor
public class HandoverConfirmationService {
    private final HandoverService service;
    private final HandoverReadService reader;
    private final HandoverCatalogue catalogue;
    private final HandoverConfirmationPolicy policy;
    private final HandoverItemRepository items;
    private final HandoverRepository handovers;
    private final ClubMutationLock locks;
    private final AccountDirectory accounts;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final MembershipQuery memberships;

    @Transactional(readOnly = true)
    public PageResponse<PersonName> candidates(UUID clubId, UUID id, UUID viewer, String q, int page, int size) {
        service.requireMember(clubId, viewer);
        var handover = service.find(clubId, id);
        if (!policy.elected(handover, viewer)) throw new BusinessException(ErrorCode.FORBIDDEN);
        if (!"OPEN".equals(handover.getStatus())) throw new BusinessException(ErrorCode.HANDOVER_CLOSED);
        HandoverService.validatePage(page, size);
        String search = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        var ids = memberships.findWorkingByClub(clubId).stream().map(member -> member.accountId()).toList();
        var rows = accounts.namesOf(ids).values().stream().filter(person -> person.fullName().toLowerCase(Locale.ROOT).contains(search))
            .sorted(Comparator.comparing(PersonName::fullName).thenComparing(PersonName::id)).toList();
        int start = (int) Math.min((long) page * size, rows.size());
        return new PageResponse<>(rows.subList(start, Math.min(start + size, rows.size())), page, size, rows.size(), (rows.size() + size - 1) / size);
    }

    @Transactional
    public HandoverDetailResponse confirm(UUID clubId, UUID id, UUID actorId, HandoverConfirmationRequest request, boolean substitute) {
        locks.acquire(clubId);
        service.requireMember(clubId, actorId);
        var handover = service.find(clubId, id);
        if (substitute ? !policy.substitute(handover, actorId) : !policy.elected(handover, actorId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        var body = request.body();
        if (body == null || !body.isObject()) throw new BusinessException(ErrorCode.VALIDATION);
        var rows = body.path("items");
        if (!rows.isArray() || rows.isEmpty() || rows.size() > 100) throw invalid("items", "validation.handover.confirmations");
        var stored = catalogue.sync(handover, HandoverService.view(service.term(clubId, handover.getFromTermId())));
        var own = new HashMap<UUID, HandoverItem>();
        stored.forEach(item -> own.put(item.getId(), item));
        var selected = new ArrayList<HandoverItem>();
        var indices = new ArrayList<Integer>();
        var seen = new HashSet<UUID>();
        var malformed = new BusinessException(ErrorCode.VALIDATION);
        var stale = new BusinessException(ErrorCode.VERSION_CONFLICT);
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            String field = "items[" + i + "]";
            UUID itemId = uuid(row.path("itemId"));
            var item = own.get(itemId);
            if (item == null || !seen.add(itemId)) {
                malformed.withFieldError(field + ".itemId", "validation.handover.confirmationItem");
                continue;
            }
            var version = row.path("version");
            if (!version.isIntegralNumber() || !version.canConvertToLong() || version.longValue() < 0) {
                malformed.withFieldError(field + ".version", "validation.version.required");
                continue;
            }
            selected.add(item);
            indices.add(i);
            if (version.longValue() != item.getVersion()) stale.withFieldError(field, "validation.handover.staleItem");
        }
        if (!substitute && !malformed.getFieldErrorKeys().isEmpty()) throw malformed;
        if (!stale.getFieldErrorKeys().isEmpty()) throw stale;
        if (!"OPEN".equals(handover.getStatus())) throw new BusinessException(ErrorCode.HANDOVER_CLOSED);
        var blocked = new BusinessException(ErrorCode.ITEM_NOT_CONFIRMABLE);
        var permissions = new HandoverConfirmationPolicy.Access(!substitute, substitute);
        for (int i = 0; i < selected.size(); i++) {
            if (!policy.actions(selected.get(i), permissions).contains(substitute ? "SUBSTITUTE_CONFIRM" : "CONFIRM")) {
                blocked.withFieldError("items[" + indices.get(i) + "].itemId", "validation.handover.notConfirmable");
            }
        }
        if (!blocked.getFieldErrorKeys().isEmpty()) throw blocked;
        if (!malformed.getFieldErrorKeys().isEmpty()) throw malformed;
        String reason = null;
        if (substitute) {
            var value = body.path("reason");
            reason = value.isString() ? value.stringValue().trim() : "";
            if (reason.length() < 5 || reason.length() > 500) throw invalid("reason", "validation.handover.substituteReason");
        }
        var decisions = new ArrayList<LeadDecision>();
        for (int i = 0; i < selected.size(); i++) {
            var item = selected.get(i);
            decisions.add(decision(clubId, item, rows.get(i).path("eventLead"), substitute, "items[" + i + "].eventLead"));
        }
        var actor = person(actorId);
        var now = Instant.now(clock);
        var changes = new ArrayList<HandoverItemsConfirmed.Item>();
        for (int i = 0; i < selected.size(); i++) {
            var item = selected.get(i);
            var decision = decisions.get(i);
            changes.add(new HandoverItemsConfirmed.Item(item.getId(), item.getTitle(), item.getStatus(), decision == null ? null : decision.person().id()));
            item.confirm(actor, now, decision, reason);
            items.save(item);
        }
        items.flush();
        handover.refreshCatalogue();
        handovers.saveAndFlush(handover);
        var recipients = substitute ? handover.getAppointments().stream().map(row -> row.userId()).distinct()
            .filter(person -> policy.elected(handover, person)).toList() : List.<UUID>of();
        events.publishEvent(new HandoverItemsConfirmed(clubId, id, actorId, reason, changes, recipients));
        items.flush();
        return reader.response(handover, stored, actorId);
    }

    private LeadDecision decision(UUID clubId, HandoverItem item, JsonNode requested, boolean substitute, String field) {
        boolean supplied = !requested.isMissingNode() && !requested.isNull();
        if (!HandoverConfirmationPolicy.needsDecision(item)) {
            if (supplied) throw invalid(field, "validation.handover.unexpectedLead");
            return null;
        }
        var current = item.getPayload().event().lead();
        String action = substitute ? "KEEP" : requested.path("action").isString() ? requested.path("action").stringValue() : "";
        if ("KEEP".equals(action) && current != null && policy.eligibleLead(clubId, current.id())) return new LeadDecision("KEEP", current);
        if ("REPLACE".equals(action)) {
            var candidate = uuid(requested.path("userId"));
            if (!policy.eligibleLead(clubId, candidate)) throw invalid(field + ".userId", "validation.handover.leadCandidate");
            return new LeadDecision(current != null && current.id().equals(candidate) ? "KEEP" : "REPLACE", person(candidate));
        }
        throw invalid(field, "validation.handover.leadDecision");
    }

    private PersonName person(UUID id) {
        return accounts.namesOf(List.of(id)).getOrDefault(id, new PersonName(id, "Người dùng không còn tồn tại"));
    }

    private static UUID uuid(JsonNode node) {
        if (!node.isString()) return null;
        try { return UUID.fromString(node.stringValue()); }
        catch (IllegalArgumentException ignored) { return null; }
    }

    private static BusinessException invalid(String field, String message) {
        return new BusinessException(ErrorCode.VALIDATION).withFieldError(field, message);
    }
}
