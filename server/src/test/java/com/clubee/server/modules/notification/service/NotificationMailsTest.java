package com.clubee.server.modules.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import com.clubee.server.modules.account.api.AccountContact;
import com.clubee.server.modules.mail.api.MailOutbox;
import com.clubee.server.modules.mail.api.OutgoingMail;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.entity.Notification;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationMailsTest {

	@Mock
	private MailOutbox outbox;

	@Test
	void mailCarriesTitleBodyAndInboxLink() {
		NotificationMails mails = new NotificationMails(outbox, "https://clubee.example/");
		Notification notification = Notification.system(NotificationFixtures.notice(NotificationCategory.FINANCE,
			"Khoản chi cần duyệt:\nMua dây đàn", UUID.randomUUID()));

		mails.send(new AccountContact(UUID.randomUUID(), "Nguyễn An", "an@example.com"), notification);

		ArgumentCaptor<OutgoingMail> mail = ArgumentCaptor.forClass(OutgoingMail.class);
		verify(outbox).enqueue(mail.capture());
		assertThat(mail.getValue().recipient()).isEqualTo("an@example.com");
		assertThat(mail.getValue().subject()).isEqualTo("Clubee: Khoản chi cần duyệt: Mua dây đàn");
		assertThat(mail.getValue().body()).isEqualTo("""
			Chào Nguyễn An,

			Khoản chi cần duyệt: Mua dây đàn

			Nội dung

			Xem trong Clubee: https://clubee.example/notifications
			""");
	}

	@Test
	void longSubjectIsCutWithEllipsis() {
		String subject = NotificationMails.subjectOf("ă".repeat(300));

		assertThat(subject.codePointCount(0, subject.length())).isEqualTo(NotificationMails.SUBJECT_MAX);
		assertThat(subject).startsWith("Clubee: ").endsWith("ă…");
	}

}
