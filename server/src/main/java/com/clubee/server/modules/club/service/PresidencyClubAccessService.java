package com.clubee.server.modules.club.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.PresidencyClubAccess;
import com.clubee.server.modules.club.repository.ClubRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
class PresidencyClubAccessService implements PresidencyClubAccess {
	private final ClubRepository clubs;
	@Override
	public void requireWritable(java.util.UUID clubId) {
		var club = clubs.findByIdForUpdate(clubId).orElseThrow(() -> new BusinessException(ErrorCode.CLUB_NOT_FOUND));
		if (club.isDissolved()) throw new BusinessException(ErrorCode.CLUB_DISSOLVED);
	}
}
