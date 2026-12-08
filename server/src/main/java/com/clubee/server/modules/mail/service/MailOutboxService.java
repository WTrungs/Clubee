package com.clubee.server.modules.mail.service;

import com.clubee.server.modules.mail.api.MailOutbox;
import com.clubee.server.modules.mail.api.OutgoingMail;
import com.clubee.server.modules.mail.entity.OutboxMail;
import com.clubee.server.modules.mail.repository.OutboxMailRepository;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class MailOutboxService implements MailOutbox {

	private final OutboxMailRepository repository;

	private final Clock clock;

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void enqueue(OutgoingMail mail) {
		repository.save(OutboxMail.pending(mail.recipient(), mail.subject(), mail.body(), clock.instant()));
	}

}
