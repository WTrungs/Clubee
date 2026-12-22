package com.clubee.server.modules.asset.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;

import com.clubee.server.modules.asset.entity.AssetLoan;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.SentNotices;
import com.clubee.server.modules.notification.api.SentNotices.Sent;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AssetNoticesTest {

	private static final Instant NOW = Instant.parse("2026-11-10T03:00:00Z");

	private static final LocalDate TODAY = LocalDate.of(2026, 11, 10);

	private final UUID clubId = UUID.randomUUID();

	private final UUID borrowerId = UUID.randomUUID();

	private final UUID managerId = UUID.randomUUID();

	private final SentNotices sent = new SentNotices();

	@Mock
	private AssetGuard guard;

	private AssetNotices notices;

	@BeforeEach
	void setUp() {
		notices = new AssetNotices(sent, guard);
		lenient().when(guard.assetManagerIds(clubId)).thenReturn(Set.of(managerId));
	}

	@Test
	void requestGoesToAssetManagers() {
		AssetLoan loan = loan(TODAY);

		notices.requested(loan);

		Sent notice = sent.only();
		assertThat(notice.recipients()).containsExactly(managerId);
		assertThat(notice.title()).isEqualTo("Trần Lan xin mượn 2 Micro không dây");
		assertThat(notice.body()).isEqualTo("Tập văn nghệ");
		assertThat(notice.notice().category()).isEqualTo(NotificationCategory.ASSET);
		assertThat(notice.notice().target()).isEqualTo(NotificationTarget.assetLoan(clubId, loan.getId()));
	}

	@Test
	void managerWhoBorrowsIsNotToldAboutTheirOwnRequest() {
		lenient().when(guard.assetManagerIds(clubId)).thenReturn(Set.of(borrowerId));

		notices.requested(loan(TODAY));

		assertThat(sent.all()).isEmpty();
	}

	@Test
	void approvalSaysWhetherTheAssetIsHandedOverNowOrLater() {
		AssetLoan now = loan(TODAY);
		now.approve(managerId, NOW);
		AssetLoan later = loan(TODAY.plusDays(2));
		later.approve(managerId, NOW);

		notices.approved(now, TODAY);
		notices.approved(later, TODAY);

		assertThat(sent.titlesFor(borrowerId)).containsExactly(
			"Đã giao 2 Micro không dây cho bạn", "Đã duyệt cho bạn mượn 2 Micro không dây");
		assertThat(sent.all()).extracting(Sent::body).containsExactly(
			"Hạn trả ngày 15/11/2026.", "Nhận từ ngày 12/11/2026, hạn trả ngày 15/11/2026.");
	}

	@Test
	void rejectionAndReturnGoToTheBorrower() {
		AssetLoan rejected = loan(TODAY);
		rejected.reject(managerId, NOW, "Đang bảo trì");
		AssetLoan returned = loan(TODAY);
		returned.markReturned(managerId, NOW, 2, 0, 0, null);

		notices.rejected(rejected);
		notices.returned(returned);

		assertThat(sent.titlesFor(borrowerId)).containsExactly(
			"Yêu cầu mượn Micro không dây bị từ chối", "CLB đã nhận lại 2 Micro không dây");
		assertThat(sent.all()).extracting(Sent::body).containsExactly("Đang bảo trì", "");
	}

	@Test
	void overdueLoanTellsTheBorrowerAndOtherManagers() {
		lenient().when(guard.assetManagerIds(clubId)).thenReturn(Set.of(managerId, borrowerId));

		notices.overdue(loan(TODAY));

		assertThat(sent.all()).extracting(Sent::recipients)
			.containsExactly(List.of(borrowerId), List.of(managerId));
		assertThat(sent.all()).extracting(Sent::title).containsExactly(
			"Đã quá hạn trả 2 Micro không dây", "Trần Lan quá hạn trả 2 Micro không dây");
		assertThat(sent.all()).extracting(Sent::body).containsExactly(
			"Hãy trả tài sản cho CLB sớm nhất có thể.", "Hạn trả là ngày 15/11/2026.");
		assertThat(sent.all()).allSatisfy(notice -> assertThat(notice.notice().actorId()).isNull());
	}

	private AssetLoan loan(LocalDate borrowOn) {
		AssetLoan loan = AssetLoan.request(clubId, UUID.randomUUID(), "Micro không dây", borrowerId, "Trần Lan", 2,
			"Tập văn nghệ", borrowOn, LocalDate.of(2026, 11, 15), NOW);
		ReflectionTestUtils.setField(loan, "id", UUID.randomUUID());
		return loan;
	}

}
