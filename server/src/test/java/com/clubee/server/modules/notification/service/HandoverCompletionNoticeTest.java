package com.clubee.server.modules.notification.service;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.clubee.server.modules.notification.api.*;
import com.clubee.server.modules.term.api.HandoverCompleted;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class HandoverCompletionNoticeTest {
    @Test
    void sendsEachCategoryWithActorAndContinuesWhenOneCategoryFails() {
        var notifier = mock(Notifier.class);
        var listener = new HandoverNoticeListener(notifier);
        var actor = UUID.randomUUID();
        var next = UUID.randomUUID();
        var previous = UUID.randomUUID();
        var eventId = UUID.randomUUID();
        var change = new HandoverCompleted(UUID.randomUUID(), UUID.randomUUID(), actor, "Nhiệm kỳ mới", List.of(actor, next),
            List.of(next), List.of(new HandoverCompleted.Lead(eventId, previous, next)));
        doThrow(new IllegalStateException("Delivery unavailable")).when(notifier).notify(anyList(), argThat(notice -> notice.category() == NotificationCategory.TERM));
        listener.notifyCompletion(change);
        verify(notifier).notify(eq(List.of(actor, next)), argThat(notice -> notice.category() == NotificationCategory.TERM && notice.actorId().equals(actor)));
        verify(notifier).notify(eq(List.of(next)), argThat(notice -> notice.category() == NotificationCategory.POSITION && notice.actorId().equals(actor)));
        verify(notifier).notify(eq(List.of(previous, next)), argThat(notice -> notice.category() == NotificationCategory.EVENT && notice.target().id().equals(eventId.toString())));
    }
}
