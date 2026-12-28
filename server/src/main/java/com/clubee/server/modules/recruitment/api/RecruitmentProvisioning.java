package com.clubee.server.modules.recruitment.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface RecruitmentProvisioning {

	void createIfMissing(UUID clubId, UUID actorId, UUID departmentId, String name,
		Instant opensAt, Instant closesAt, List<UUID> judgeIds);
}
