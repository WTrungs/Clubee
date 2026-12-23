package com.clubee.server.modules.notification.service;

import com.clubee.server.modules.account.api.AccountContact;
import com.clubee.server.modules.mail.api.MailOutbox;
import com.clubee.server.modules.mail.api.OutgoingMail;
import com.clubee.server.modules.notification.entity.Notification;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class NotificationMails {

	static final int SUBJECT_MAX = 200;

	private static final String SUBJECT_PREFIX = "Clubee: ";

	private final MailOutbox outbox;

	private final String webBaseUrl;

	NotificationMails(MailOutbox outbox, @Value("${clubee.web.base-url}") String webBaseUrl) {
		this.outbox = outbox;
		this.webBaseUrl = webBaseUrl.replaceAll("/+$", "");
	}

	void send(AccountContact contact, Notification notification) {
		String title = singleLine(notification.getTitle());
		StringBuilder body = new StringBuilder("Chào ").append(singleLine(contact.fullName())).append(",\n\n")
			.append(title).append("\n\n");
		if (!notification.getBody().isBlank()) {
			body.append(notification.getBody().strip()).append("\n\n");
		}
		body.append("Xem trong Clubee: ").append(webBaseUrl).append("/notifications\n");
		outbox.enqueue(new OutgoingMail(contact.email(), subjectOf(title), body.toString()));
	}

	static String subjectOf(String title) {
		String subject = SUBJECT_PREFIX + title;
		if (subject.codePointCount(0, subject.length()) <= SUBJECT_MAX) {
			return subject;
		}
		return subject.substring(0, subject.offsetByCodePoints(0, SUBJECT_MAX - 1)) + "…";
	}

	private static String singleLine(String value) {
		return value.replaceAll("[\\p{Cntrl}\\u2028\\u2029]+", " ").strip();
	}

}
