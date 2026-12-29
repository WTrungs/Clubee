package com.clubee.server.modules.notification.api;

import java.util.Collection;
import java.util.UUID;

public interface Notifier {

	void notify(Collection<UUID> recipients, Notice notice);

}
