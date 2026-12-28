package com.clubee.server.modules.event.api;

import com.clubee.server.modules.org.api.Permission;
import java.util.Set;

public record EventGrants(Set<Permission> inEvents, Set<Permission> inSubcommittees) {

	public static final EventGrants NONE = new EventGrants(Set.of(), Set.of());

	public EventGrants {
		inEvents = Set.copyOf(inEvents);
		inSubcommittees = Set.copyOf(inSubcommittees);
	}

}
