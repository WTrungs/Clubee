package com.clubee.server.modules.club.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.club.api.NewActivityGate;
import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.entity.ClubStatus;
import com.clubee.server.modules.club.repository.ClubRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class NewActivityGateService implements NewActivityGate {

	private final ClubRepository clubs;

	@Override
	@Transactional(readOnly = true)
	public boolean isOpen(UUID clubId) {
		return statusOf(clubId) == ClubStatus.ACTIVE;
	}

	@Override
	@Transactional(readOnly = true)
	public void requireOpen(UUID clubId) {
		switch (statusOf(clubId)) {
			case ACTIVE -> {
			}
			case SUSPENDED -> throw new BusinessException(ErrorCode.CLUB_SUSPENDED);
			case DISSOLVED -> throw new BusinessException(ErrorCode.CLUB_DISSOLVED);
		}
	}

	private ClubStatus statusOf(UUID clubId) {
		return clubs.findById(clubId).map(Club::getStatus)
			.orElseThrow(() -> new BusinessException(ErrorCode.CLUB_NOT_FOUND));
	}

}
