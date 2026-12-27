package com.clubee.server.modules.term.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.term.api.*;
import com.clubee.server.modules.term.entity.Handover;
import com.clubee.server.modules.term.entity.HandoverItem;
import com.clubee.server.modules.term.repository.HandoverItemRepository;
import com.clubee.server.modules.term.repository.HandoverRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class HandoverCatalogue {
    private final HandoverItemRepository items;
    private final HandoverRepository handovers;
    private final ObjectProvider<HandoverSourceProvider> sources;
    private final Clock clock;
    private final HandoverConfirmationPolicy confirmations;

    @Transactional(propagation = Propagation.MANDATORY)
    public List<HandoverItem> sync(Handover handover, TermView fromTerm) {
        var stored = new ArrayList<>(items.findByClubIdAndHandoverId(handover.getClubId(), handover.getId()));
        if (!"OPEN".equals(handover.getStatus())) return sorted(stored);
        var providers = sources.orderedStream().toList();
        var covered = EnumSet.noneOf(HandoverItemKind.class);
        var current = new LinkedHashMap<String, HandoverSource>();
        var today = LocalDate.now(clock);
        var now = Instant.now(clock);
        for (var provider : providers) {
            for (var kind : provider.kinds()) {
                if (!covered.add(kind)) throw new BusinessException(ErrorCode.HANDOVER_DATA_INCONSISTENT);
            }
            for (var source : provider.load(fromTerm, today, now)) {
                if (!provider.kinds().contains(source.kind()) || current.put(key(source.kind(), source.refId()), source) != null) {
                    throw new BusinessException(ErrorCode.HANDOVER_DATA_INCONSISTENT);
                }
            }
        }
        if (!covered.equals(EnumSet.allOf(HandoverItemKind.class))) throw new BusinessException(ErrorCode.HANDOVER_DATA_INCONSISTENT);
        boolean changed = false;
        for (var item : stored) {
            boolean refreshed = item.refresh(current.remove(key(item.getKind(), item.getRefId())));
            var confirmation = item.getConfirmation();
            if (confirmation != null && confirmation.eventLead() != null
                && !confirmations.eligibleLead(handover.getClubId(), confirmation.eventLead().person().id())) {
                item.invalidateConfirmation();
                refreshed = true;
            }
            if (refreshed) {
                items.save(item);
                changed = true;
            }
        }
        for (var source : current.values()) {
            var item = HandoverItem.pending(handover, source);
            items.save(item);
            stored.add(item);
            changed = true;
        }
        if (changed) {
            items.flush();
            handover.refreshCatalogue();
            handovers.saveAndFlush(handover);
        }
        return sorted(stored);
    }

    public static Map<String, Object> counts(List<HandoverItem> items) {
        var result = new LinkedHashMap<String, Object>(count(items));
        var byKind = new LinkedHashMap<HandoverItemKind, Map<String, Integer>>();
        for (var kind : HandoverItemKind.values()) byKind.put(kind, count(items.stream().filter(item -> item.getKind() == kind).toList()));
        result.put("byKind", byKind);
        return result;
    }

    private static Map<String, Integer> count(List<HandoverItem> items) {
        return Map.of("total", items.size(), "pending", (int) items.stream().filter(item -> "PENDING".equals(item.getStatus())).count(),
            "confirmed", (int) items.stream().filter(item -> "CONFIRMED".equals(item.getStatus())).count(),
            "resolved", (int) items.stream().filter(item -> "RESOLVED".equals(item.getStatus())).count());
    }

    private static List<HandoverItem> sorted(List<HandoverItem> items) {
        return items.stream().sorted(Comparator.comparing(HandoverItem::getKind)
            .thenComparingInt(item -> switch (item.getStatus()) { case "PENDING" -> 0; case "CONFIRMED" -> 1; default -> 2; })
            .thenComparing(HandoverItem::getSortKey).thenComparing(HandoverItem::getId)).toList();
    }

    private static String key(HandoverItemKind kind, UUID id) { return kind + "|" + id; }
}
