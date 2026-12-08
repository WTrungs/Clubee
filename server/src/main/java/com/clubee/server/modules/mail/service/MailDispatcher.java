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

@Slf4j
@Service
public class MailDispatcher {

	private final OutboxMailRepository repository;

	private final JavaMailSender mailSender;

	private final Clock clock;

	private final String from;

	public MailDispatcher(OutboxMailRepository repository, JavaMailSender mailSender, Clock clock,
			@Value("${clubee.mail.from}") String from) {
		this.repository = repository;
		this.mailSender = mailSender;
		this.clock = clock;
		this.from = from;
	}

	public void dispatchDue() {
		repository.findTop20ByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAt(MailStatus.PENDING, clock.instant())
			.forEach(this::send);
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
