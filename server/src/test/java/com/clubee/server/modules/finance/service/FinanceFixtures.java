package com.clubee.server.modules.finance.service;

import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.finance.api.EventFundAccess;
import com.clubee.server.modules.finance.api.EventFundSource;
import com.clubee.server.modules.finance.api.FundEvent;
import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.FinanceCategory;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Flow;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.org.api.Permission;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.test.util.ReflectionTestUtils;

final class FinanceFixtures {

	static final UUID CLUB_ID = UUID.randomUUID();

	static final LocalDate TODAY = LocalDate.of(2026, 12, 18);

	static final Instant NOW = Instant.parse("2026-12-18T03:00:00Z");

	private FinanceFixtures() {
	}

	static FinanceViewer viewer(UUID accountId, Set<Permission> clubPermissions) {
		return viewer(accountId, clubPermissions, Set.of());
	}

	static FinanceViewer viewer(UUID accountId, Set<Permission> clubPermissions, Set<Permission> leadPermissions) {
		return viewer(accountId, clubPermissions, leadPermissions, EventFundAccess.NONE);
	}

	static FinanceViewer viewer(UUID accountId, Set<Permission> clubPermissions, Set<Permission> leadPermissions,
		EventFundAccess events) {
		return new FinanceViewer(new ClubSnapshot(CLUB_ID, "CLB Guitar", LocalDate.of(2020, 9, 1), false), accountId,
			true, clubPermissions, leadPermissions, events);
	}

	static FinanceViewer eventLead(UUID accountId, UUID eventId) {
		return viewer(accountId, Set.of(), Set.of(), new EventFundAccess(Set.of(eventId), Set.of(eventId)));
	}

	static FinanceViewer outsider(UUID accountId, UUID visibleEventId) {
		return new FinanceViewer(new ClubSnapshot(CLUB_ID, "CLB Guitar", LocalDate.of(2020, 9, 1), false), accountId,
			false, Set.of(), Set.of(), new EventFundAccess(Set.of(), Set.of(visibleEventId)));
	}

	static FinanceViewer dissolvedViewer(UUID accountId, Set<Permission> clubPermissions) {
		return new FinanceViewer(new ClubSnapshot(CLUB_ID, "CLB Guitar", LocalDate.of(2020, 9, 1), true), accountId,
			true, clubPermissions, Set.of(), EventFundAccess.NONE);
	}

	static Set<Permission> treasurer() {
		return EnumSet.of(Permission.FIN_01, Permission.FIN_02, Permission.FIN_03, Permission.FIN_04,
			Permission.FIN_05, Permission.FIN_06, Permission.FIN_07, Permission.FIN_08, Permission.FIN_09,
			Permission.FIN_10, Permission.FIN_11, Permission.FIN_12, Permission.FIN_13, Permission.FIN_14,
			Permission.FIN_15);
	}

	static Set<Permission> president() {
		Set<Permission> permissions = treasurer();
		permissions.removeAll(EnumSet.of(Permission.FIN_02, Permission.FIN_03, Permission.FIN_05, Permission.FIN_09,
			Permission.FIN_10, Permission.FIN_11, Permission.FIN_12));
		return permissions;
	}

	static Set<Permission> departmentLead() {
		return EnumSet.of(Permission.FIN_01, Permission.FIN_07);
	}

	static Fund generalFund() {
		Fund fund = Fund.general(CLUB_ID);
		ReflectionTestUtils.setField(fund, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(fund, "createdAt", NOW);
		return fund;
	}

	static Fund eventFund(UUID eventId) {
		Fund fund = Fund.event(CLUB_ID, eventId);
		ReflectionTestUtils.setField(fund, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(fund, "createdAt", NOW);
		return fund;
	}

	static FundEvent event(UUID id, String name, String status) {
		return new FundEvent(id, name, status, NOW, "ENDED".equals(status), "CANCELLED".equals(status));
	}

	static FundEvents fundEvents(FundEvent... events) {
		return fundEvents(null, List.of(), events);
	}

	static FundEvents fundEvents(ClubQuery clubQuery, List<UUID> coHostClubIds, FundEvent... events) {
		return new FundEvents(new EventFundSource() {

			@Override
			public List<FundEvent> find(Collection<UUID> eventIds) {
				return Arrays.stream(events).filter(event -> eventIds.contains(event.id())).toList();
			}

			@Override
			public EventFundAccess accessOf(UUID clubId, UUID accountId) {
				return EventFundAccess.NONE;
			}

			@Override
			public List<UUID> coHostClubIdsOf(UUID eventId) {
				return coHostClubIds;
			}

		}, clubQuery);
	}

	static FinanceTransaction proposal(Fund fund, UUID proposerId, long amount) {
		return persisted(FinanceTransaction.expenseProposal(fund, amount, FinanceCategory.EQUIPMENT, "Mua dây đàn",
			proposerId, TODAY, NOW));
	}

	static FinanceTransaction income(Fund fund, UUID actorId, long amount) {
		return persisted(FinanceTransaction.income(fund, amount, FinanceCategory.SPONSORSHIP, "Tài trợ", TODAY,
			actorId, NOW));
	}

	static FinanceTransaction decrease(Fund fund, FinanceTransaction original, UUID actorId, long amount) {
		return persisted(FinanceTransaction.adjustment(fund, original, Flow.OUT, amount, "Ghi nhầm số", actorId,
			TODAY, NOW));
	}

	static Advance advance(Fund fund, UUID requesterId, long amount) {
		Advance advance = Advance.propose(fund, requesterId, amount, "Mua dây đàn cho buổi tập",
			FinanceCategory.EQUIPMENT, TODAY.plusDays(14));
		ReflectionTestUtils.setField(advance, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(advance, "createdAt", NOW);
		ReflectionTestUtils.setField(advance, "version", 3L);
		return advance;
	}

	static FinanceTransaction persisted(FinanceTransaction transaction) {
		ReflectionTestUtils.setField(transaction, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(transaction, "createdAt", NOW);
		ReflectionTestUtils.setField(transaction, "version", 3L);
		return transaction;
	}

}
