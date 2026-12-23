package com.clubee.server.modules.club.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.club.dto.ClubDetailResponse;
import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.file.api.StoredFileContent;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.Permission;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class ClubImageService {

	private final ClubRepository clubRepository;

	private final ClubGuard clubGuard;

	private final ClubAccess clubAccess;

	private final ClubImageFiles imageFiles;

	private final ClubService clubService;

	@Transactional
	public ClubDetailResponse changeLogo(UUID clubId, UUID accountId, MultipartFile file) {
		Club club = editable(clubId, accountId);
		club.changeLogo(imageFiles.store(ClubImageKind.LOGO, accountId, file));
		clubRepository.saveAndFlush(club);
		return clubService.get(clubId, accountId);
	}

	@Transactional
	public ClubDetailResponse changeCover(UUID clubId, UUID accountId, MultipartFile file) {
		Club club = editable(clubId, accountId);
		club.changeCover(imageFiles.store(ClubImageKind.COVER, accountId, file));
		clubRepository.saveAndFlush(club);
		return clubService.get(clubId, accountId);
	}

	@Transactional(readOnly = true)
	public StoredFileContent logo(UUID clubId, UUID viewerId) {
		return imageFiles.load(ClubImageKind.LOGO, clubGuard.visible(clubId, viewerId).getLogoFileId());
	}

	@Transactional(readOnly = true)
	public StoredFileContent cover(UUID clubId, UUID viewerId) {
		return imageFiles.load(ClubImageKind.COVER, clubGuard.visible(clubId, viewerId).getCoverFileId());
	}

	private Club editable(UUID clubId, UUID accountId) {
		clubRepository.findByIdForUpdate(clubId);
		Club club = clubGuard.write(clubId, accountId).club();
		if (!clubAccess.can(clubId, accountId, Permission.CLB_01, AccessScope.club())) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.club.forbidden.profile");
		}
		return club;
	}

}
