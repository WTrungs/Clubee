package com.clubee.server.modules.roster.service;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.response.Pages;
import com.clubee.server.modules.member.api.MembershipRecords;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.roster.dto.MemberFacetsResponse;
import com.clubee.server.modules.roster.dto.MemberFacetsResponse.DepartmentFacet;
import com.clubee.server.modules.roster.dto.MemberFilter;
import com.clubee.server.modules.roster.dto.MemberSummaryResponse;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MemberListService {

	private static final int DEFAULT_SIZE = 50;

	private final RosterGate gate;

	private final MemberSearch search;

	private final MembershipRecords records;

	private final DepartmentQuery departments;

	@Transactional(readOnly = true)
	public PageResponse<MemberSummaryResponse> list(String clubId, UUID accountId, MemberFilter filter, int page,
		int size) {
		MemberSearch.Result found = search.find(gate.enter(clubId, accountId), filter);
		return Pages.slice(found.members(), page, size, DEFAULT_SIZE, found.context()::summary);
	}

	@Transactional(readOnly = true)
	public MemberFacetsResponse facets(String clubId, UUID accountId) {
		RosterViewer viewer = gate.enter(clubId, accountId);
		return new MemberFacetsResponse(departments.findAll(viewer.clubId()).stream()
			.map(department -> new DepartmentFacet(department.id(), department.name(), department.closed()))
			.toList(), records.joinYears(viewer.clubId()));
	}

}
