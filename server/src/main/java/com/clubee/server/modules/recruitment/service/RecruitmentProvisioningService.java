package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.org.api.RecruitmentPositionRecorder;
import com.clubee.server.modules.recruitment.api.RecruitmentProvisioning;
import com.clubee.server.modules.recruitment.dto.RecruitmentConfiguration;
import com.clubee.server.modules.recruitment.dto.RecruitmentRequest;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.entity.RecruitmentJudge;
import com.clubee.server.modules.recruitment.repository.RecruitmentJudgeRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@Profile("dev")
public class RecruitmentProvisioningService implements RecruitmentProvisioning {

	private final RecruitmentRepository recruitments;
	private final RecruitmentJudgeRepository judges;
	private final RecruitmentPositionRecorder positions;
	private final JsonMapper json;
	private final ClubMutationLock locks;

	public RecruitmentProvisioningService(RecruitmentRepository recruitments, RecruitmentJudgeRepository judges,
		RecruitmentPositionRecorder positions, JsonMapper json, ClubMutationLock locks) {
		this.recruitments = recruitments;
		this.judges = judges;
		this.positions = positions;
		this.json = json;
		this.locks = locks;
	}

	@Override
	@Transactional
	public void createIfMissing(UUID clubId, UUID actorId, UUID departmentId, String name,
		Instant opensAt, Instant closesAt, List<UUID> judgeIds) {
		locks.acquire(clubId);
		if (recruitments.findByClubIdOrderByOpensAtDesc(clubId).stream().anyMatch(row -> row.getName().equals(name))) {
			return;
		}
		var configuration = new RecruitmentConfiguration(
			List.of(new RecruitmentRequest.Quota(departmentId, 8)),
			List.of(new RecruitmentRequest.Round(UUID.randomUUID(), "Hồ sơ"),
				new RecruitmentRequest.Round(UUID.randomUUID(), "Phỏng vấn")),
			List.of(new RecruitmentRequest.Question(UUID.randomUUID(), "Bạn muốn đóng góp gì cho câu lạc bộ?", true)),
			List.of(new RecruitmentRequest.Criterion(UUID.randomUUID(), "Động lực", 10)));
		var row = recruitments.saveAndFlush(Recruitment.create(clubId, actorId, name,
			"Tuyển thành viên tham gia hoạt động của câu lạc bộ.", opensAt, closesAt,
			json.writeValueAsString(configuration)));
		for (UUID judgeId : judgeIds) {
			judges.saveAndFlush(RecruitmentJudge.assign(clubId, row.getId(), judgeId, actorId));
			positions.grant(clubId, actorId, judgeId, row.getId());
		}
	}
}
