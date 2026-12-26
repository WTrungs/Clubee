package com.clubee.server.modules.term.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.modules.term.api.*;
import com.clubee.server.modules.term.repository.TermRepository;
import java.time.Clock;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import com.clubee.server.modules.term.repository.TermHistoryRepository;
import tools.jackson.databind.json.JsonMapper;

class TermHistoryServiceTest {
    @Test
    void missingSnapshotNeverFallsBackToCurrentSources() {
        var access = mock(TermQueryService.class);
        var terms = mock(TermRepository.class);
        var histories = mock(TermHistoryRepository.class);
        ObjectProvider<TermHistorySource> sources = mock(ObjectProvider.class);
        var club = UUID.randomUUID(); var term = UUID.randomUUID(); var viewer = UUID.randomUUID();
        when(access.status(club, term, viewer)).thenReturn(TermStatus.CLOSED);
        when(histories.find(club, term)).thenReturn(java.util.Optional.empty());
        var service = new TermHistoryService(access, terms, sources, histories, JsonMapper.builder().build(), Clock.systemUTC());
        assertThatThrownBy(() -> service.overview(club, term, viewer)).isInstanceOfSatisfying(BusinessException.class,
            error -> org.assertj.core.api.Assertions.assertThat(error.getErrorCode()).isEqualTo(com.clubee.server.common.exception.ErrorCode.TERM_HISTORY_UNAVAILABLE));
        verifyNoInteractions(terms, sources);
    }

    @Test
    void preparingTermDoesNotReadSourcesOrStoredHistory() {
        var access = mock(TermQueryService.class);
        var terms = mock(TermRepository.class);
        var jdbc = mock(TermHistoryRepository.class);
        ObjectProvider<TermHistorySource> sources = mock(ObjectProvider.class);
        var club = UUID.randomUUID(); var term = UUID.randomUUID(); var viewer = UUID.randomUUID();
        when(access.status(club, term, viewer)).thenReturn(TermStatus.PREPARING);
        var service = new TermHistoryService(access, terms, sources, jdbc, JsonMapper.builder().build(), Clock.systemUTC());
        assertThatThrownBy(() -> service.overview(club, term, viewer)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(terms, sources, jdbc);
    }

    @Test
    void invalidPaginationIsRejectedBeforeReadingHistory() {
        var access = mock(TermQueryService.class);
        var terms = mock(TermRepository.class);
        var jdbc = mock(TermHistoryRepository.class);
        ObjectProvider<TermHistorySource> sources = mock(ObjectProvider.class);
        var service = new TermHistoryService(access, terms, sources, jdbc, JsonMapper.builder().build(), Clock.systemUTC());
        assertThatThrownBy(() -> service.ledger(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), Integer.MAX_VALUE, 201))
            .isInstanceOf(BusinessException.class);
        verifyNoInteractions(access, terms, sources, jdbc);
    }
}
