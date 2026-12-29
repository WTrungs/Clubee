package com.clubee.server.modules.club.api;

import java.util.UUID;

public interface NewActivityGate {

	boolean isOpen(UUID clubId);

	void requireOpen(UUID clubId);

}
