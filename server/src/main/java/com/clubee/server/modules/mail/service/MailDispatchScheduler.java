package com.clubee.server.modules.mail.service;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnBooleanProperty(name = "clubee.mail.dispatch-enabled", matchIfMissing = true)
class MailDispatchScheduler {

	private final MailDispatcher dispatcher;

	@Scheduled(fixedDelayString = "${clubee.mail.dispatch-delay}")
	void dispatch() {
		dispatcher.dispatchDue();
	}

}
