package com.clubee.server.modules.finance.service;

import static com.clubee.server.modules.finance.service.FinanceFixtures.CLUB_ID;
import static com.clubee.server.modules.finance.service.FinanceFixtures.NOW;
import static com.clubee.server.modules.finance.service.FinanceFixtures.TODAY;
import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.modules.finance.entity.DuesCampaign;
import com.clubee.server.modules.finance.entity.DuesExemptionKind;
import com.clubee.server.modules.finance.entity.DuesItem;
import com.clubee.server.modules.finance.entity.DuesItemStatus;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DuesRulesTest {

	private final UUID treasurerId = UUID.randomUUID();

	private final DuesCampaign campaign = DuesCampaign.open(CLUB_ID, "Học kỳ 1", 50_000, TODAY.plusDays(7),
		treasurerId, NOW);

	@Test
	void treasurerGetsEveryActionUntilSomeonePays() {
		FinanceViewer treasurer = FinanceFixtures.viewer(treasurerId, FinanceFixtures.treasurer());

		assertThat(DuesViews.campaignActions(treasurer, campaign, false))
			.containsExactly("EDIT", "EDIT_AMOUNT", "SET_EXEMPTION", "RECORD_PAYMENT", "CLOSE");
		assertThat(DuesViews.campaignActions(treasurer, campaign, true))
			.containsExactly("EDIT", "SET_EXEMPTION", "RECORD_PAYMENT", "CLOSE");
		assertThat(DuesViews.campaignActions(FinanceFixtures.viewer(UUID.randomUUID(), FinanceFixtures.president()),
			campaign, false)).isEmpty();
		assertThat(DuesViews.campaignActions(FinanceFixtures.dissolvedViewer(treasurerId, FinanceFixtures.treasurer()),
			campaign, false)).isEmpty();

		campaign.close(treasurerId, NOW);
		assertThat(DuesViews.campaignActions(treasurer, campaign, false)).isEmpty();
	}

	@Test
	void itemStatusFollowsPaymentsAndExemption() {
		DuesItem item = DuesItem.snapshot(campaign, UUID.randomUUID(), UUID.randomUUID(), "Nguyễn An", null);
		assertThat(item.status()).isEqualTo(DuesItemStatus.UNPAID);

		item.recordPayment(20_000);
		assertThat(item.status()).isEqualTo(DuesItemStatus.PARTIAL);
		assertThat(item.owed()).isEqualTo(30_000);

		item.exempt(DuesExemptionKind.REDUCED, 20_000L, 50_000, "Hoàn cảnh khó khăn", treasurerId, NOW);
		assertThat(item.status()).isEqualTo(DuesItemStatus.PAID);
		assertThat(item.settled()).isTrue();

		DuesItem exempt = DuesItem.snapshot(campaign, UUID.randomUUID(), UUID.randomUUID(), "Lê Bình", null);
		exempt.exempt(DuesExemptionKind.EXEMPT, null, 50_000, "Ban cán sự lớp", treasurerId, NOW);
		assertThat(exempt.status()).isEqualTo(DuesItemStatus.EXEMPT);
		assertThat(exempt.getAmountDue()).isZero();
		assertThat(exempt.owed()).isZero();
	}

}
