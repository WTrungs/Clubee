package com.clubee.server.modules.mail.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.mail.entity.MailStatus;
import com.clubee.server.modules.mail.entity.OutboxMail;
import com.clubee.server.modules.mail.repository.OutboxMailRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.transaction.support.TransactionOperations;

@ExtendWith(MockitoExtension.class)
class MailDispatcherTest {

	private static final Instant NOW = Instant.parse("2026-12-08T03:00:00Z");

	@Mock
	private OutboxMailRepository repository;

	@Mock
	private JavaMailSender mailSender;

	private Instant dueAt = NOW;

	@Test
	void sendsDueMailAndErasesBody() {
		OutboxMail mail = due();

		dispatcher().dispatchDue();

		ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(mailSender).send(sent.capture());
		assertThat(sent.getValue().getFrom()).isEqualTo("no-reply@clubee.local");
		assertThat(sent.getValue().getTo()).containsExactly("an@example.com");
		assertThat(sent.getValue().getText()).isEqualTo("Nội dung");
		assertThat(mail.getStatus()).isEqualTo(MailStatus.SENT);
		assertThat(mail.getBody()).isNull();
		verify(repository).save(mail);
	}

	@Test
	void retriesThreeTimesThenGivesUp() {
		OutboxMail mail = due();
		doThrow(new MailSendException("SMTP không phản hồi")).when(mailSender).send(any(SimpleMailMessage.class));

		for (Duration delay : List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15))) {
			dispatcher().dispatchDue();
			dueAt = mail.getNextAttemptAt();
			assertThat(mail.getStatus()).isEqualTo(MailStatus.PENDING);
			assertThat(mail.getNextAttemptAt()).isEqualTo(NOW.plus(delay));
			assertThat(mail.getBody()).isNotNull();
		}
		dispatcher().dispatchDue();

		assertThat(mail.getAttempts()).isEqualTo(4);
		assertThat(mail.getStatus()).isEqualTo(MailStatus.FAILED);
		assertThat(mail.getBody()).isNull();
		assertThat(mail.getLastError()).contains("SMTP không phản hồi");
	}

	private OutboxMail due() {
		OutboxMail mail = OutboxMail.pending("an@example.com", "Tiêu đề", "Nội dung", NOW);
		when(repository.findFirstByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAt(MailStatus.PENDING, NOW))
			.thenAnswer(invocation -> Optional.of(mail)
				.filter(found -> found.getStatus() == MailStatus.PENDING && found.getNextAttemptAt().equals(dueAt)));
		return mail;
	}

	private MailDispatcher dispatcher() {
		return new MailDispatcher(repository, mailSender, Clock.fixed(NOW, ZoneOffset.UTC),
			TransactionOperations.withoutTransaction(), "no-reply@clubee.local");
	}

}
