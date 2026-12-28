package com.clubee.server.modules.task.api;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface MemberTasks {

	List<MemberTask> activeInClub(UUID clubId, UUID accountId);

	List<MemberTask> activeInSubcommittees(Collection<UUID> subcommitteeIds, UUID accountId);

}
