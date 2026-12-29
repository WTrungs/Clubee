package com.clubee.server.modules.task.api;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public interface MemberTasks {

	List<MemberTask> activeInClub(UUID clubId, UUID accountId);

	List<MemberTask> activeInSubcommittees(Collection<UUID> subcommitteeIds, UUID accountId);

	Map<UUID, MemberTaskDetail> describe(Collection<UUID> clubIds, Collection<UUID> taskIds);

	Set<UUID> candidatesFor(UUID clubId, UUID taskId, MemberTaskPart part);

	boolean accepts(UUID clubId, UUID taskId, MemberTaskPart part, UUID accountId);

	void handOver(UUID clubId, UUID taskId, MemberTaskHandover handover);

}
