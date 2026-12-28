package com.clubee.server.modules.roster.service;

import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.org.api.Permission;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

enum MemberTransition {

	APPROVE_PROBATION(EnumSet.of(MemberStatus.PENDING), MemberStatus.PROBATION, Permission.MEM_03),
	APPROVE_ACTIVE(EnumSet.of(MemberStatus.PENDING), MemberStatus.ACTIVE, Permission.MEM_03),
	REJECT(EnumSet.of(MemberStatus.PENDING), MemberStatus.LEFT, Permission.MEM_03),
	CONFIRM(EnumSet.of(MemberStatus.PROBATION), MemberStatus.ACTIVE, Permission.MEM_07),
	PUT_ON_LEAVE(EnumSet.of(MemberStatus.ACTIVE), MemberStatus.ON_LEAVE, Permission.MEM_07),
	RETURN(EnumSet.of(MemberStatus.ON_LEAVE), MemberStatus.ACTIVE, Permission.MEM_07),
	REMOVE(EnumSet.of(MemberStatus.PROBATION, MemberStatus.ACTIVE, MemberStatus.ON_LEAVE), MemberStatus.LEFT,
		Permission.MEM_08);

	private final Set<MemberStatus> from;

	private final MemberStatus to;

	private final Permission permission;

	MemberTransition(Set<MemberStatus> from, MemberStatus to, Permission permission) {
		this.from = from;
		this.to = to;
		this.permission = permission;
	}

	static Optional<MemberTransition> parse(String value) {
		return Arrays.stream(values()).filter(action -> action.name().equals(value)).findFirst();
	}

	boolean startsFrom(MemberStatus status) {
		return from.contains(status);
	}

	MemberStatus to() {
		return to;
	}

	Permission permission() {
		return permission;
	}

	boolean approves() {
		return this == APPROVE_PROBATION || this == APPROVE_ACTIVE;
	}

	boolean answersRequest() {
		return approves() || this == REJECT;
	}

}
