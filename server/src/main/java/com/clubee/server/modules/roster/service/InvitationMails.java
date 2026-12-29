package com.clubee.server.modules.roster.service;

import com.clubee.server.common.text.DateText;
import com.clubee.server.modules.mail.api.MailOutbox;
import com.clubee.server.modules.mail.api.OutgoingMail;
import com.clubee.server.modules.roster.entity.MemberInvitation;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class InvitationMails {

	private final MailOutbox outbox;

	private final String webBaseUrl;

	InvitationMails(MailOutbox outbox, @Value("${clubee.web.base-url}") String webBaseUrl) {
		this.outbox = outbox;
		this.webBaseUrl = webBaseUrl.replaceAll("/+$", "");
	}

	void send(MemberInvitation invitation, String clubName, String inviterName) {
		outbox.enqueue(new OutgoingMail(invitation.getEmail(), "Lời mời gia nhập " + singleLine(clubName), """
			Chào bạn,

			%s mời bạn gia nhập %s trên Clubee. Mở liên kết sau để xem CLB và gửi yêu cầu gia nhập:
			%s/invite/%s

			Lời mời dùng một lần, chỉ dành cho tài khoản có địa chỉ email này và còn hiệu lực đến %s.
			Nếu bạn không quen người mời, hãy bỏ qua thư này.
			""".formatted(singleLine(inviterName), singleLine(clubName), webBaseUrl, invitation.getToken(),
			DateText.dateTime(invitation.getExpiresAt()))));
	}

	private static String singleLine(String value) {
		return value.replaceAll("[\\p{Cntrl}\\u2028\\u2029]+", " ");
	}

}
