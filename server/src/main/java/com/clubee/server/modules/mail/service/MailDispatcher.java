package com.clubee.server.modules.mail.service;

import com.clubee.server.modules.mail.entity.MailStatus;
import com.clubee.server.modules.mail.entity.OutboxMail;
import com.clubee.server.modules.mail.repository.OutboxMailRepository;
import java.time.Clock;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

@Slf4j
@Service
public class MailDispatcher {

	private static final int BATCH_SIZE = 20;

	private final OutboxMailRepository repository;

	private final JavaMailSender mailSender;

	private final Clock clock;

	private final TransactionOperations transactions;

	private final String from;

	public MailDispatcher(OutboxMailRepository repository, JavaMailSender mailSender, Clock clock,
			TransactionOperations transactions, @Value("${clubee.mail.from}") String from) {
		this.transactions = transactions;
		this.repository = repository;
		this.mailSender = mailSender;
		this.clock = clock;
		this.from = from;
	}

	public void dispatchDue() {
		for (int sent = 0; sent < BATCH_SIZE; sent++) {
			if (!Boolean.TRUE.equals(transactions.execute(status -> sendNextDue()))) {
				return;
			}
		}
	}

	private boolean sendNextDue() {
		return repository
			.findFirstByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAt(MailStatus.PENDING, clock.instant())
			.map(mail -> {
				send(mail);
				return true;
			})
			.orElse(false);
	}

	private void send(OutboxMail mail) {
		SimpleMailMessage message = new SimpleMailMessage();
		message.setFrom(from);
		message.setTo(mail.getRecipient());
		message.setSubject(mail.getSubject());
		message.setText(mail.getBody());
		try {
			mailSender.send(message);
			mail.markSent(clock.instant());
		}
		catch (MailException ex) {
			mail.markFailed(clock.instant(), ex.getMessage());
			log.warn("Mail {} failed on attempt {} ({})", mail.getId(), mail.getAttempts(), ex.getClass().getSimpleName());
		}
		repository.save(mail);
	}

}
