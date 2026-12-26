package com.clubee.server.modules.term.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.term.api.*;
import com.clubee.server.modules.term.entity.Handover;
import com.clubee.server.modules.term.entity.HandoverItem;
import com.clubee.server.modules.term.repository.HandoverItemRepository;
import com.clubee.server.modules.term.repository.HandoverRepository;
import java.time.*;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class HandoverCatalogueTest {
    @Mock HandoverItemRepository items;
    @Mock HandoverRepository handovers;
    @Mock ObjectProvider<HandoverSourceProvider> providers;
    @Mock HandoverSourceProvider provider;
    @Mock HandoverConfirmationPolicy confirmations;
    HandoverCatalogue catalogue;
    Handover handover;
    TermView term;
    HandoverItem existing;

    @BeforeEach
    void setUp() {
        UUID club = UUID.randomUUID();
        term = new TermView(UUID.randomUUID(), club, "Nhiệm kỳ", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), TermStatus.HANDING_OVER);
        handover = Handover.start(club, term.id(), UUID.randomUUID(), new PersonName(UUID.randomUUID(), "Thành viên thử"));
        ReflectionTestUtils.setField(handover, "id", UUID.randomUUID());
        existing = HandoverItem.pending(handover, new HandoverSource(HandoverItemKind.FUND, UUID.randomUUID(), "Quỹ chung",
            new HandoverPayload(new HandoverPayload.FundInfo("GENERAL", 0, 0, null), null, null, null, null, null), List.of(), "0"));
        when(items.findByClubIdAndHandoverId(club, handover.getId())).thenReturn(List.of(existing));
        when(providers.orderedStream()).thenReturn(Stream.of(provider));
        catalogue = new HandoverCatalogue(items, handovers, providers, Clock.fixed(Instant.parse("2026-12-26T00:00:00Z"), ZoneOffset.UTC), confirmations);
    }

    @Test
    void aMissingProviderCannotResolveExistingObligations() {
        when(provider.kinds()).thenReturn(Set.of(HandoverItemKind.FUND));
        when(provider.load(any(), any(), any())).thenReturn(List.of());
        assertThatThrownBy(() -> catalogue.sync(handover, term)).isInstanceOfSatisfying(BusinessException.class,
            error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.HANDOVER_DATA_INCONSISTENT));
        assertThat(existing.getStatus()).isEqualTo("PENDING");
        verify(items, never()).save(any());
        verifyNoInteractions(handovers);
    }

    @Test
    void aSourceFailureDoesNotPartiallyRefreshTheCatalogue() {
        when(provider.kinds()).thenReturn(EnumSet.allOf(HandoverItemKind.class));
        when(provider.load(any(), any(), any())).thenThrow(new IllegalStateException("Source unavailable"));
        assertThatThrownBy(() -> catalogue.sync(handover, term)).isInstanceOf(IllegalStateException.class);
        assertThat(existing.getStatus()).isEqualTo("PENDING");
        verify(items, never()).save(any());
        verifyNoInteractions(handovers);
    }
}
