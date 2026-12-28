package com.clubee.server.modules.notification.service;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnBooleanProperty(name = "clubee.push.dispatch-enabled", matchIfMissing = true)
class PushDispatchScheduler {

	private final PushDispatcher dispatcher;

	@Scheduled(fixedDelayString = "${clubee.push.dispatch-delay}")
	void dispatch() {
		dispatcher.dispatchDue();
	}

}
