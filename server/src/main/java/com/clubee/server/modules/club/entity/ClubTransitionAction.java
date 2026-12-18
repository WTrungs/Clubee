package com.clubee.server.modules.club.entity;

import java.util.Optional;

public enum ClubTransitionAction {

	SUSPEND, REACTIVATE, DISSOLVE;

	public Optional<ClubStatus> targetFrom(ClubStatus current) {
		ClubStatus target = switch (this) {
			case SUSPEND -> current == ClubStatus.ACTIVE ? ClubStatus.SUSPENDED : null;
			case REACTIVATE -> current == ClubStatus.SUSPENDED ? ClubStatus.ACTIVE : null;
			case DISSOLVE -> current == ClubStatus.DISSOLVED ? null : ClubStatus.DISSOLVED;
		};
		return Optional.ofNullable(target);
	}

}
