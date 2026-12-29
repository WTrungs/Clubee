package com.clubee.server.modules.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.modules.mail.api.MailOutbox;
import com.clubee.server.modules.mail.api.OutgoingMail;
import com.clubee.server.modules.mail.service.MailDispatcher;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatcher;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@Import(TestcontainersConfig.class)
class MailOutboxIT {

	@Autowired
	private MailOutbox outbox;

	@Autowired
	private MailDispatcher dispatcher;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@MockitoBean
	private JavaMailSender mailSender;

	@Test
	void sentMailIsMarkedAndErased() {
		enqueue("gui@example.com");

		dispatcher.dispatchDue();

		assertThat(row("gui@example.com")).containsEntry("status", "SENT").containsEntry("attempts", 1).containsEntry("body", null);
	}

	@Test
	void failedMailWaitsForTheNextAttempt() {
		doThrow(new MailSendException("SMTP không phản hồi")).when(mailSender).send(argThat(sentTo("loi@example.com")));
		enqueue("loi@example.com");

		dispatcher.dispatchDue();
		dispatcher.dispatchDue();

		assertThat(row("loi@example.com")).containsEntry("status", "PENDING").containsEntry("attempts", 1);
		verify(mailSender, times(1)).send(argThat(sentTo("loi@example.com")));
	}

	@Test
	void mailBeingSentIsSkippedByAnotherDispatcher() throws Exception {
		CountDownLatch sending = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		doAnswer(invocation -> {
			sending.countDown();
			release.await(30, TimeUnit.SECONDS);
			return null;
		}).when(mailSender).send(argThat(sentTo("trung@example.com")));
		enqueue("trung@example.com");

		CompletableFuture<Void> first = CompletableFuture.runAsync(dispatcher::dispatchDue);
		assertThat(sending.await(10, TimeUnit.SECONDS)).isTrue();
		CompletableFuture.runAsync(dispatcher::dispatchDue).get(10, TimeUnit.SECONDS);
		release.countDown();
		first.get(10, TimeUnit.SECONDS);

		verify(mailSender, times(1)).send(argThat(sentTo("trung@example.com")));
		assertThat(row("trung@example.com")).containsEntry("status", "SENT").containsEntry("attempts", 1);
	}

	private void enqueue(String recipient) {
		transactionTemplate.executeWithoutResult(status -> outbox.enqueue(new OutgoingMail(recipient, "Tiêu đề", "Nội dung")));
	}

	private Map<String, Object> row(String recipient) {
		return jdbcTemplate.queryForMap("SELECT status, attempts, body FROM mail_outbox WHERE recipient = ?", recipient);
	}

	private static ArgumentMatcher<SimpleMailMessage> sentTo(String recipient) {
		return message -> message != null && message.getTo() != null && Arrays.asList(message.getTo()).contains(recipient);
	}

}
