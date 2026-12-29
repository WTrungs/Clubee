package com.clubee.server.modules.term.service;

import com.clubee.server.common.exception.*;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.modules.term.api.*;
import com.clubee.server.modules.term.api.TermHistoryProvisioning;
import com.clubee.server.modules.term.repository.TermRepository;
import java.time.Clock;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import com.clubee.server.modules.term.repository.TermHistoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class TermHistoryService implements TermHistoryProvisioning {
    private final TermQueryService access;
    private final TermRepository terms;
    private final ObjectProvider<TermHistorySource> sources;
    private final TermHistoryRepository histories;
    private final JsonMapper json;
    private final Clock clock;

    @Override
    @Transactional
    public void captureIfMissing(UUID clubId, UUID termId) {
        if (histories.find(clubId, termId).isEmpty()) {
            capture(HandoverService.view(terms.findByIdAndClubId(termId, clubId).orElseThrow()));
        }
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void capture(TermView term) {
        var payload = current(term);
        histories.insert(term.clubId(), payload);
    }

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public TermHistoryData.Overview overview(UUID clubId, UUID termId, UUID viewerId) {
        var data = read(clubId, termId, viewerId);
        return new TermHistoryData.Overview(data.term(), data.board(), data.departments(), data.generalFund(), data.capturedAt());
    }

    @Transactional(readOnly = true)
    public PageResponse<TermHistoryData.Entry> ledger(UUID clubId, UUID termId, UUID viewerId, int page, int size) {
        if (page < 0 || size < 1 || size > 200) throw new BusinessException(ErrorCode.VALIDATION);
        var data = read(clubId, termId, viewerId);
        var rows = data.ledger();
        int start = (int) Math.min((long) page * size, rows.size());
        return new PageResponse<>(new ArrayList<>(rows.subList(start, Math.min(start + size, rows.size()))),
            page, size, rows.size(), (rows.size() + size - 1) / size);
    }

    private TermHistoryData read(UUID clubId, UUID termId, UUID viewerId) {
        var status = access.status(clubId, termId, viewerId);
        if (status == TermStatus.PREPARING) throw new BusinessException(ErrorCode.TERM_NOT_STARTED);
        if (status != TermStatus.CLOSED) return current(HandoverService.view(terms.findByIdAndClubId(termId, clubId).orElseThrow()));
        return histories.find(clubId, termId).orElseThrow(() -> new BusinessException(ErrorCode.TERM_HISTORY_UNAVAILABLE));
    }

    private TermHistoryData current(TermView term) {
        var result = new LinkedHashMap<String, Object>();
        result.put("term", Map.of("id", term.id(), "name", term.name(), "startOn", term.startOn(), "endOn", term.endOn(), "status", term.status()));
        sources.orderedStream().forEach(source -> {
            var part = source.capture(term);
            if (part.board() != null) result.put("board", part.board());
            if (part.departments() != null) result.put("departments", part.departments());
            if (part.ledger() != null) { result.put("ledger", part.ledger()); result.put("generalFund", part.generalFund()); }
        });
        if (!result.keySet().containsAll(List.of("board", "departments", "ledger", "generalFund"))) throw new BusinessException(ErrorCode.HANDOVER_DATA_INCONSISTENT);
        result.put("capturedAt", term.status() == TermStatus.CLOSED ? clock.instant() : null);
        return json.convertValue(result, TermHistoryData.class);
    }
}
