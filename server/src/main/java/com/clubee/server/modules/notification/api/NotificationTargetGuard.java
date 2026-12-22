package com.clubee.server.modules.notification.api;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface NotificationTargetGuard {

	Set<NotificationTargetType> types();

	Optional<String> denialOf(UUID accountId, NotificationTarget target);

}
