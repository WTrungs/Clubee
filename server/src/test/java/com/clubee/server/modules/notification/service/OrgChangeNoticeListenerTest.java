package com.clubee.server.modules.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.Notifier;
import com.clubee.server.modules.org.api.OrgPositionChanged;
import com.clubee.server.modules.org.api.OrgRoleChanged;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class OrgChangeNoticeListenerTest {
	private final Notifier notifier = mock(Notifier.class);
	private final OrgChangeNoticeListener listener = new OrgChangeNoticeListener(notifier);

	@Test
	void positionTargetsStructureOrEventAndIncludesEffectiveDate() {
		UUID club = UUID.randomUUID();
		UUID actor = UUID.randomUUID();
		UUID holder = UUID.randomUUID();
		UUID event = UUID.randomUUID();
		listener.positionChanged(new OrgPositionChanged(club, actor, holder, null, "Cố vấn", "GRANT_ROLE", LocalDate.of(2027, 1, 2)));
		listener.positionChanged(new OrgPositionChanged(club, actor, holder, event, "Trưởng BTC", "REVOKE_ROLE", LocalDate.of(2027, 1, 3)));
		var notices = ArgumentCaptor.forClass(Notice.class);
		verify(notifier, times(2)).notify(eq(List.of(holder)), notices.capture());
		assertThat(notices.getAllValues().getFirst().target().type().name()).isEqualTo("STRUCTURE");
		assertThat(notices.getAllValues().getFirst().body()).contains("02/01/2027");
		assertThat(notices.getAllValues().getLast().target().type().name()).isEqualTo("EVENT");
		assertThat(notices.getAllValues().getLast().target().id()).isEqualTo(event.toString());
	}

	@Test
	void roleRecipientsAreDeduplicatedAndDeliveryErrorsDoNotEscape() {
		UUID holder = UUID.randomUUID();
		var change = new OrgRoleChanged(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "Cố vấn", List.of(holder, holder));
		listener.roleChanged(change);
		var notice = ArgumentCaptor.forClass(Notice.class);
		verify(notifier).notify(eq(List.of(holder)), notice.capture());
		assertThat(notice.getValue().target().type().name()).isEqualTo("ROLES");
		doThrow(new IllegalStateException()).when(notifier).notify(any(), any());
		assertThatCode(() -> listener.roleChanged(change)).doesNotThrowAnyException();
	}
}
