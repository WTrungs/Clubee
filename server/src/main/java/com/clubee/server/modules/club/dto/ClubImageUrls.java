package com.clubee.server.modules.club.dto;

import com.clubee.server.modules.club.entity.Club;
import java.util.UUID;

public final class ClubImageUrls {

	private static final String PREFIX = "/api/v1/public/clubs/";

	private ClubImageUrls() {
	}

	public static String logo(Club club, boolean member) {
		return url(club, "/logo", club.getLogoFileId(), member);
	}

	public static String cover(Club club, boolean member) {
		return url(club, "/cover", club.getCoverFileId(), member);
	}

	private static String url(Club club, String image, UUID fileId, boolean member) {
		if (fileId == null || (!club.isActive() && !member)) {
			return null;
		}
		return PREFIX + club.getId() + image + "?v=" + fileId;
	}

}
