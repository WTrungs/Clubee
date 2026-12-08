package com.clubee.server.modules.account.service;

import com.clubee.server.modules.mail.api.MailOutbox;
import com.clubee.server.modules.mail.api.OutgoingMail;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class AccountMails {

	private final MailOutbox outbox;

	private final String webBaseUrl;

	AccountMails(MailOutbox outbox, @Value("${clubee.web.base-url}") String webBaseUrl) {
		this.outbox = outbox;
		this.webBaseUrl = webBaseUrl.replaceAll("/+$", "");
	}

	void emailVerification(String recipient, String fullName, String token, Duration lifetime) {
		outbox.enqueue(new OutgoingMail(recipient, "Xác thực email tài khoản Clubee", """
			Chào %s,

			Bạn vừa đăng ký tài khoản Clubee. Mở liên kết sau để xác thực email và kích hoạt tài khoản:
			%s/verify-email?token=%s

			Liên kết hết hạn sau %s. Nếu bạn không đăng ký, hãy bỏ qua thư này.
			""".formatted(singleLine(fullName), webBaseUrl, token, describe(lifetime))));
	}

	void passwordReset(String recipient, String fullName, String token, Duration lifetime) {
		outbox.enqueue(new OutgoingMail(recipient, "Đặt lại mật khẩu Clubee", """
			Chào %s,

			Mở liên kết sau để đặt mật khẩu mới. Liên kết dùng một lần và hết hạn sau %d phút:
			%s/reset-password?token=%s

			Nếu bạn không yêu cầu, hãy bỏ qua thư này; mật khẩu của bạn không đổi.
			""".formatted(singleLine(fullName), lifetime.toMinutes(), webBaseUrl, token)));
	}

	void emailChange(String recipient, String fullName, String token, Duration lifetime) {
		outbox.enqueue(new OutgoingMail(recipient, "Xác thực email mới cho tài khoản Clubee", """
			Chào %s,

			Mở liên kết sau để xác nhận dùng địa chỉ này đăng nhập Clubee:
			%s/verify-email?token=%s

			Liên kết hết hạn sau %s. Nếu bạn không yêu cầu, hãy bỏ qua thư này.
			""".formatted(singleLine(fullName), webBaseUrl, token, describe(lifetime))));
	}

	private static String describe(Duration lifetime) {
		return lifetime.toMinutes() % 60 == 0 ? lifetime.toHours() + " giờ" : lifetime.toMinutes() + " phút";
	}

	private static String singleLine(String value) {
		return value.replaceAll("[\\p{Cntrl}\\u2028\\u2029]+", " ");
	}

}
