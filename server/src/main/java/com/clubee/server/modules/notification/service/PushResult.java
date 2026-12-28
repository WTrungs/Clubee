package com.clubee.server.modules.notification.service;

import java.time.Duration;

record PushResult(PushOutcome outcome, String error, Duration retryAfter) {

	static PushResult sent() {
		return new PushResult(PushOutcome.SENT, null, Duration.ZERO);
	}

	static PushResult tokenInvalid(String error) {
		return new PushResult(PushOutcome.TOKEN_INVALID, error, Duration.ZERO);
	}

	static PushResult retry(String error, Duration retryAfter) {
		return new PushResult(PushOutcome.RETRY, error, retryAfter);
	}

	static PushResult unreachable(String error) {
		return new PushResult(PushOutcome.UNREACHABLE, error, Duration.ZERO);
	}

	static PushResult rejected(String error) {
		return new PushResult(PushOutcome.REJECTED, error, Duration.ZERO);
	}

}
