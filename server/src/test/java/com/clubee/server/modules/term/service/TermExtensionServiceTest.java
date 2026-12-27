package com.clubee.server.modules.term.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.term.api.TermExtended;
import com.clubee.server.modules.term.api.TermExtensionContext;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.dto.ExtendTermRequest;
import com.clubee.server.modules.term.entity.Term;
import com.clubee.server.modules.term.entity.TermExtension;
import com.clubee.server.modules.term.repository.TermExtensionRepository;
import com.clubee.server.modules.term.repository.TermRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class TermExtensionServiceTest {
	private static final UUID CLUB = UUID.randomUUID();
	private static final UUID ACTOR = UUID.randomUUID();
	private static final UUID TERM = UUID.randomUUID();
	@Mock private TermRepository terms;
	@Mock private TermExtensionRepository extensions;
	@Mock private MembershipQuery memberships;
	@Mock private ObjectProvider<TermExtensionContext> provider;
	@Mock private TermExtensionContext context;
	@Mock private AccountDirectory accounts;
	@Mock private ClubMutationLock locks;
	@Mock private ApplicationEventPublisher events;
	private TermExtensionService service;
	private Term term;

	@BeforeEach
	void setUp() {
		service = new TermExtensionService(terms, extensions, memberships, provider, accounts, locks, events,
			Clock.fixed(Instant.parse("2026-12-25T18:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh")));
		term = Term.of(CLUB, "Nhiệm kỳ", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 25), TermStatus.RUNNING, ACTOR);
		ReflectionTestUtils.setField(term, "id", TERM);
		lenient().when(provider.getObject()).thenReturn(context);
		lenient().when(context.canExtend(CLUB, ACTOR)).thenReturn(true);
		lenient().when(memberships.findCurrent(CLUB, ACTOR)).thenReturn(Optional.of(
			new MembershipView(UUID.randomUUID(), CLUB, ACTOR, MemberStatus.ACTIVE, term.getStartOn())));
		lenient().when(terms.findByIdAndClubId(TERM, CLUB)).thenReturn(Optional.of(term));
	}

	@Test
	void extendsOverdueTermWithTrimmedReasonSnapshotsAndEventAfterSaves() {
		var moved = new TermExtensionContext.MovedPosition(UUID.randomUUID(), ACTOR, "Role tùy chỉnh");
		when(context.extend(any(), any())).thenReturn(List.of(moved));
		when(accounts.namesOf(List.of(ACTOR))).thenReturn(Map.of(ACTOR, new PersonName(ACTOR, "Tên lúc gia hạn")));
		when(terms.saveAndFlush(term)).thenAnswer(call -> {
			ReflectionTestUtils.setField(term, "version", 1L);
			return term;
		});
		var result = service.extend(CLUB, TERM, ACTOR, new ExtendTermRequest("2027-12-25", "  Lý do hợp lệ  ", 0L));
		assertThat(result.endOn()).isEqualTo(LocalDate.of(2027, 12, 25));
		assertThat(result.version()).isEqualTo(1);
		var history = ArgumentCaptor.forClass(TermExtension.class);
		verify(extensions).saveAndFlush(history.capture());
		assertThat(history.getValue().getReason()).isEqualTo("Lý do hợp lệ");
		assertThat(history.getValue().getActorName()).isEqualTo("Tên lúc gia hạn");
		assertThat(history.getValue().getPositionIds()).containsExactly(moved.id());
		var order = inOrder(locks, memberships, context, terms, extensions, events);
		order.verify(locks).acquire(CLUB);
		order.verify(memberships).findCurrent(CLUB, ACTOR);
		order.verify(terms).findByIdAndClubId(TERM, CLUB);
		order.verify(context).canExtend(CLUB, ACTOR);
		order.verify(context).extend(any(), any());
		order.verify(terms).saveAndFlush(term);
		order.verify(extensions).saveAndFlush(any());
		order.verify(events).publishEvent(any(TermExtended.class));
		order.verify(terms).flush();
	}

	@ParameterizedTest
	@CsvSource({"2026-12-25,valid reason", "2026-12-26,valid reason", "2027-12-26,valid reason",
		"2027-02-29,valid reason", "2027-13-01,valid reason", "invalid,valid reason", "2027-01-01,abcd"})
	void rejectsInvalidFieldsWithoutMutation(String date, String reason) {
		assertCode(() -> service.extend(CLUB, TERM, ACTOR, new ExtendTermRequest(date, reason, 0L)), ErrorCode.VALIDATION);
		verify(context, never()).extend(any(), any());
		verifyNoInteractions(extensions, events);
		assertThat(term.getEndOn()).isEqualTo(LocalDate.of(2026, 12, 25));
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 4, 501})
	void rejectsReasonOutsideTrimmedLengthBounds(int length) {
		assertCode(() -> service.extend(CLUB, TERM, ACTOR,
			new ExtendTermRequest("2027-01-01", "  " + "a".repeat(length) + "  ", 0L)), ErrorCode.VALIDATION);
		verifyNoInteractions(extensions, events);
	}

	@ParameterizedTest
	@ValueSource(ints = {5, 500})
	void acceptsReasonAtBothBounds(int length) {
		service.extend(CLUB, TERM, ACTOR, new ExtendTermRequest("2027-01-01", "  " + "a".repeat(length) + "  ", 0L));
		var history = ArgumentCaptor.forClass(TermExtension.class);
		verify(extensions).saveAndFlush(history.capture());
		assertThat(history.getValue().getReason()).hasSize(length);
	}

	@ParameterizedTest
	@CsvSource({"PREPARING", "HANDING_OVER", "CLOSED"})
	void rejectsOtherStates(TermStatus status) {
		ReflectionTestUtils.setField(term, "status", status);
		assertCode(() -> service.extend(CLUB, TERM, ACTOR, request()), ErrorCode.TERM_NOT_RUNNING);
		verifyNoInteractions(extensions, events);
	}

	@Test
	void checksMemberScopePermissionAndVersionBeforeState() {
		when(memberships.findCurrent(CLUB, ACTOR)).thenReturn(Optional.empty());
		assertCode(() -> service.extend(CLUB, TERM, ACTOR, request()), ErrorCode.NOT_A_MEMBER);
		verify(terms, never()).findByIdAndClubId(any(), any());
		when(memberships.findCurrent(CLUB, ACTOR)).thenReturn(Optional.of(
			new MembershipView(UUID.randomUUID(), CLUB, ACTOR, MemberStatus.ACTIVE, term.getStartOn())));
		when(terms.findByIdAndClubId(TERM, CLUB)).thenReturn(Optional.empty());
		assertCode(() -> service.extend(CLUB, TERM, ACTOR, request()), ErrorCode.TERM_NOT_FOUND);
		when(terms.findByIdAndClubId(TERM, CLUB)).thenReturn(Optional.of(term));
		when(context.canExtend(CLUB, ACTOR)).thenReturn(false);
		assertCode(() -> service.extend(CLUB, TERM, ACTOR, request()), ErrorCode.FORBIDDEN);
		when(context.canExtend(CLUB, ACTOR)).thenReturn(true);
		assertCode(() -> service.extend(CLUB, TERM, ACTOR, new ExtendTermRequest("invalid", "", 1L)), ErrorCode.VERSION_CONFLICT);
	}

	private static ExtendTermRequest request() {
		return new ExtendTermRequest("2027-01-01", "Lý do hợp lệ", 0L);
	}

	private static void assertCode(Runnable action, ErrorCode code) {
		assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessException.class,
			error -> assertThat(error.getErrorCode()).isEqualTo(code));
	}
}
