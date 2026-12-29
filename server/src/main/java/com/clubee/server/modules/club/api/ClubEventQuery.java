package com.clubee.server.modules.club.api;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;

public interface ClubEventQuery {

	List<PublicActivity> ongoingActivities(UUID clubId);

	Page<PublicActivity> pastActivities(UUID clubId, int page, int size);

	List<String> unclosedEventNames(UUID clubId);

	boolean isGuest(UUID clubId, UUID accountId);

}
