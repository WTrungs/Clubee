package com.clubee.server.modules.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.*;

import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.Notifier;
import com.clubee.server.modules.term.api.TermExtended;
import com.clubee.server.modules.term.api.TermExtensionContext.MovedPosition;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class TermExtensionNoticeListenerTest {
	private final Notifier notifier = mock(Notifier.class);
	private final TermExtensionNoticeListener listener = new TermExtensionNoticeListener(notifier);

	@Test
	void groupsPositionsByHolderAndUsesTermDestination() {
		UUID holder = UUID.randomUUID();
		var event = change(List.of(new MovedPosition(UUID.randomUUID(), holder, "Điều phối"),
			new MovedPosition(UUID.randomUUID(), holder, "Phó ban")));
		listener.notifyHolders(event);
		var notice = ArgumentCaptor.forClass(Notice.class);
		verify(notifier).notify(eq(List.of(holder)), notice.capture());
		assertThat(notice.getValue().body()).contains("Điều phối, Phó ban", "31/01/2027");
		assertThat(notice.getValue().target().type().name()).isEqualTo("TERM");
		assertThat(notice.getValue().actorId()).isEqualTo(event.actorId());
	}

	@Test
	void noPositionsMeansNoNotificationsAndDeliveryFailureDoesNotPropagate() {
		listener.notifyHolders(change(List.of()));
		verifyNoInteractions(notifier);
		doThrow(new IllegalStateException("Delivery unavailable")).when(notifier).notify(any(), any());
		assertThatCode(() -> listener.notifyHolders(change(List.of(
			new MovedPosition(UUID.randomUUID(), UUID.randomUUID(), "Điều phối"))))).doesNotThrowAnyException();
	}

	private static TermExtended change(List<MovedPosition> positions) {
		return new TermExtended(UUID.randomUUID(), UUID.randomUUID(), "Nhiệm kỳ", UUID.randomUUID(),
			LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 31), "Lùi lịch đại hội", positions);
	}
}
