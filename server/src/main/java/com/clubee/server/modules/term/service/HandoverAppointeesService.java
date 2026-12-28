package com.clubee.server.modules.term.service;

import com.clubee.server.modules.term.api.HandoverAppointees;
import com.clubee.server.modules.term.api.OpenHandover;
import com.clubee.server.modules.term.entity.ElectedAppointment;
import com.clubee.server.modules.term.repository.HandoverRepository;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class HandoverAppointeesService implements HandoverAppointees {

	private static final String OPEN = "OPEN";

	private final HandoverRepository handovers;

	@Override
	@Transactional(readOnly = true)
	public Optional<OpenHandover> findOpen(UUID clubId) {
		return handovers.findByClubIdAndStatus(clubId, OPEN)
			.map(handover -> new OpenHandover(handover.getId(), handover.getAppointments().stream()
				.map(ElectedAppointment::userId)
				.collect(Collectors.toSet())));
	}

}
