package com.clubee.server.modules.document.service;

import com.clubee.server.modules.document.repository.ClubDocumentRepository;
import com.clubee.server.modules.term.api.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class HandoverDocumentSource implements HandoverSourceProvider {
    private final ClubDocumentRepository documents;

    @Override
    public Set<HandoverItemKind> kinds() { return Set.of(HandoverItemKind.DOCUMENTS); }

    @Override
    @Transactional(readOnly = true)
    public List<HandoverSource> load(TermView from, LocalDate today, Instant now) {
        var rows = documents.findByClubIdAndTermId(from.clubId(), from.id());
        if (rows.isEmpty()) return List.of();
        var payload = new HandoverPayload(null, null, null, null, new HandoverPayload.DocumentsInfo(from.name(), rows.size()), null);
        var revisions = rows.stream().map(document -> new HandoverSource.Revision(document.getId().toString(), document.getVersion(),
            document.getCurrentVersion() + "|" + document.getFileId())).toList();
        return List.of(new HandoverSource(HandoverItemKind.DOCUMENTS, from.id(), "Tài liệu " + from.name(), payload, revisions, ""));
    }
}
