package com.clubee.server.modules.member.service;

import com.clubee.server.modules.member.api.MembershipCounts;
import com.clubee.server.modules.member.api.MembershipStatistics;
import com.clubee.server.modules.member.repository.MembershipRepository;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class MembershipStatisticsService implements MembershipStatistics {

	private final MembershipRepository membershipRepository;

	@Override
	@Transactional(readOnly = true)
	public MembershipCounts countsOf(UUID clubId, LocalDate from, LocalDate to) {
		return membershipRepository.countsOf(clubId, from, to);
	}

}
