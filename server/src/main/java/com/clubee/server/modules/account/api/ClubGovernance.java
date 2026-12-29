package com.clubee.server.modules.account.api;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface ClubGovernance {
	State findHolders(UUID clubId);
	TransferResult forceTransfer(UUID clubId, TransferCommand command);

	enum Status { RESOLVED, NO_CURRENT_TERM, INCONSISTENT_DATA }

	record Holder(UUID accountId, Set<UUID> roleIds) {
		public Holder { roleIds = Set.copyOf(roleIds); }
	}

	record President(UUID positionId, UUID accountId, long version) {
	}

	record State(Status status, UUID termId, List<Holder> holders, President president) {
		public State {
			holders = List.copyOf(holders);
			if (status != Status.RESOLVED && (!holders.isEmpty() || president != null)) throw new IllegalArgumentException("Unresolved governance cannot contain holders");
		}
	}

	record TransferCommand(UUID administratorId, UUID candidateId, UUID expectedTermId, President expectedPresident, String reason) {
		public TransferCommand { reason = reason == null ? "" : reason.strip(); }
	}

	record TransferResult(UUID previousPositionId, UUID newPositionId, UUID newPresidentId) {
	}
}
