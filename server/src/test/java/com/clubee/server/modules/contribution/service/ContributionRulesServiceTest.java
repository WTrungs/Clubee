package com.clubee.server.modules.contribution.service;

import static com.clubee.server.modules.contribution.service.ContributionFixtures.BOARD;
import static com.clubee.server.modules.contribution.service.ContributionFixtures.CLUB_ID;
import static com.clubee.server.modules.contribution.service.ContributionFixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.contribution.api.AttendanceMark;
import com.clubee.server.modules.contribution.dto.ContributionRulesViewResponse;
import com.clubee.server.modules.contribution.dto.PersonRefResponse;
import com.clubee.server.modules.contribution.dto.UpdateContributionRulesRequest;
import com.clubee.server.modules.contribution.entity.ContributionRuleSet;
import com.clubee.server.modules.contribution.repository.ContributionRuleSetRepository;
import java.time.Clock;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ContributionRulesServiceTest {

	private final UUID presidentId = UUID.randomUUID();

	private final UUID memberId = UUID.randomUUID();

	@Mock
	private ContributionGate gate;

	@Mock
	private ContributionRuleSetRepository ruleSetRepository;

	@Mock
	private ContributionPeople people;

	private ContributionRulesService service;

	@BeforeEach
	void setUp() {
		service = new ContributionRulesService(gate, ruleSetRepository, people, Clock.fixed(NOW, ClockConfig.ZONE));
		when(gate.enter(CLUB_ID, presidentId)).thenReturn(ContributionFixtures.viewer(presidentId, BOARD));
		when(gate.enter(CLUB_ID, memberId)).thenReturn(ContributionFixtures.viewer(memberId, Set.of()));
		when(people.of(anyCollection())).thenAnswer(invocation -> {
			Collection<UUID> ids = invocation.getArgument(0);
			return ids.stream().distinct().collect(Collectors.toMap(Function.identity(),
				id -> new PersonRefResponse(id, "Lê Chủ Nhiệm")));
		});
		when(ruleSetRepository.findByClubIdOrderBySequenceDesc(CLUB_ID)).thenReturn(List.of());
	}

	@Test
	void beforeAnySaveAllPointsAreZero() {
		ContributionRulesViewResponse view = service.view(CLUB_ID, memberId);

		assertThat(view.current()).isNull();
		assertThat(view.history()).isEmpty();
		assertThat(view.version()).isZero();
		assertThat(view.allowedActions()).isEmpty();
		assertThat(view.rules().attendance()).containsExactly(Map.entry("PRESENT", 0), Map.entry("LATE", 0),
			Map.entry("EXCUSED", 0), Map.entry("ABSENT", 0));
		assertThat(view.rules().eventRoles()).containsOnlyKeys("EVENT_LEAD", "SUBCOMMITTEE_LEAD", "MEMBER",
			"COLLABORATOR");
		assertThat(service.view(CLUB_ID, presidentId).allowedActions()).containsExactly("EDIT");
	}

	@Test
	void historyListsOlderSetsNewestFirst() {
		ContributionRuleSet second = ContributionFixtures.ruleSet(2, presidentId, NOW,
			ContributionFixtures.rules(10, -5, 8, 3, 20, 10));
		ContributionRuleSet first = ContributionFixtures.ruleSet(1, presidentId, NOW.minusSeconds(3600),
			ContributionFixtures.rules(5, -2, 4, 1, 10, 5));
		when(ruleSetRepository.findByClubIdOrderBySequenceDesc(CLUB_ID)).thenReturn(List.of(second, first));

		ContributionRulesViewResponse view = service.view(CLUB_ID, memberId);

		assertThat(view.version()).isEqualTo(2);
		assertThat(view.current().id()).isEqualTo(second.getId());
		assertThat(view.rules().attendance()).containsEntry("PRESENT", 10).containsEntry("ABSENT", -5);
		assertThat(view.rules().taskLatePenalty()).isEqualTo(3);
		assertThat(view.history()).singleElement().satisfies(set -> assertThat(set.id()).isEqualTo(first.getId()));
		assertThat(view.current().createdBy().fullName()).isEqualTo("Lê Chủ Nhiệm");
	}

	@Test
	void checksPermissionThenVersionThenDissolvedThenFields() {
		assertThatThrownBy(() -> service.update(CLUB_ID, memberId, request(valid(), 0L)))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN);
				assertThat(error.getDetailKey()).isEqualTo("error.contribution.forbidden.rules");
			});
		assertThatThrownBy(() -> service.update(CLUB_ID, presidentId, request(invalid(), 3L)))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VERSION_CONFLICT));
		UUID dissolvedBoard = UUID.randomUUID();
		when(gate.enter(CLUB_ID, dissolvedBoard)).thenReturn(ContributionFixtures.dissolvedViewer(dissolvedBoard,
			BOARD));
		assertThatThrownBy(() -> service.update(CLUB_ID, dissolvedBoard, request(invalid(), 0L)))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.CLUB_DISSOLVED));
		assertThatThrownBy(() -> service.update(CLUB_ID, presidentId, request(invalid(), 0L)))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
				assertThat(error.getFieldErrorKeys()).containsOnlyKeys("attendance.ABSENT", "taskDone",
					"eventRoles.MEMBER");
			});
		assertThatThrownBy(() -> service.update(CLUB_ID, presidentId, request(null, 0L)))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getFieldErrorKeys()).hasSize(10));
		verify(ruleSetRepository, never()).saveAndFlush(any());
	}

	@Test
	void savesNextSequenceEffectiveNow() {
		when(ruleSetRepository.countByClubId(CLUB_ID)).thenReturn(1L);

		service.update(CLUB_ID, presidentId, request(valid(), 1L));

		ArgumentCaptor<ContributionRuleSet> saved = ArgumentCaptor.forClass(ContributionRuleSet.class);
		verify(ruleSetRepository).saveAndFlush(saved.capture());
		assertThat(saved.getValue().getSequence()).isEqualTo(2);
		assertThat(saved.getValue().getEffectiveFrom()).isEqualTo(NOW);
		assertThat(saved.getValue().getCreatedBy()).isEqualTo(presidentId);
		assertThat(saved.getValue().rules().pointsFor(AttendanceMark.ABSENT))
			.isEqualTo(-100);
		assertThat(saved.getValue().rules().taskDone()).isEqualTo(100);
	}

	@Test
	void concurrentSaveOfSameSequenceIsVersionConflict() {
		when(ruleSetRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("trùng"));

		assertThatThrownBy(() -> service.update(CLUB_ID, presidentId, request(valid(), 0L)))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VERSION_CONFLICT));
	}

	private static UpdateContributionRulesRequest request(UpdateContributionRulesRequest.Rules rules, Long version) {
		return new UpdateContributionRulesRequest(rules, version);
	}

	private static UpdateContributionRulesRequest.Rules valid() {
		return new UpdateContributionRulesRequest.Rules(
			Map.of("PRESENT", 10, "LATE", 5, "EXCUSED", 0, "ABSENT", -100), 100, 3,
			Map.of("EVENT_LEAD", 20, "SUBCOMMITTEE_LEAD", 15, "MEMBER", 10, "COLLABORATOR", 5));
	}

	private static UpdateContributionRulesRequest.Rules invalid() {
		Map<String, Object> roles = new HashMap<>(Map.of("EVENT_LEAD", 20, "SUBCOMMITTEE_LEAD", 15,
			"COLLABORATOR", 5));
		return new UpdateContributionRulesRequest.Rules(
			Map.of("PRESENT", 10, "LATE", 5, "EXCUSED", 0, "ABSENT", 101), 2.5, 3, roles);
	}

}
