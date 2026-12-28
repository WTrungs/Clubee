package com.clubee.server.modules.task.api;

import java.util.Objects;
import java.util.UUID;

public record MemberTaskHandover(MemberTaskPart part, UUID toId, UUID actorId, String reason, String noticeTitle) {

	public MemberTaskHandover {
		Objects.requireNonNull(part, "part");
		Objects.requireNonNull(toId, "toId");
		Objects.requireNonNull(actorId, "actorId");
		Objects.requireNonNull(reason, "reason");
		Objects.requireNonNull(noticeTitle, "noticeTitle");
	}

}
