package com.clubee.server.modules.asset.service;

import com.clubee.server.common.text.SearchText;
import com.clubee.server.modules.asset.dto.AssetMemberOptionResponse;
import com.clubee.server.modules.asset.dto.AssetPersonRef;
import com.clubee.server.modules.asset.dto.LoanProgramOptionResponse;
import com.clubee.server.modules.org.api.Permission;
import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AssetOptionService {

	private final AssetGuard guard;

	private final LoanPrograms programs;

	@Transactional(readOnly = true)
	public List<AssetMemberOptionResponse> custodianCandidates(UUID clubId, UUID accountId, String query) {
		guard.requireRosterMember(clubId, accountId);
		guard.require(Permission.AST_01, clubId, accountId);
		String keyword = SearchText.normalize(query);
		List<UUID> workingIds = guard.workingMemberIds(clubId);
		Map<UUID, String> departmentNames = guard.departmentNamesOf(clubId, workingIds);
		return guard.personRefsOf(workingIds).values().stream()
			.filter(person -> SearchText.normalize(person.fullName()).contains(keyword))
			.sorted(Comparator.comparing(AssetPersonRef::fullName, Collator.getInstance(Locale.of("vi")))
				.thenComparing(AssetPersonRef::id))
			.map(person -> new AssetMemberOptionResponse(person.id(), person.fullName(),
				departmentNames.get(person.id())))
			.toList();
	}

	@Transactional(readOnly = true)
	public List<LoanProgramOptionResponse> loanPrograms(UUID clubId, UUID accountId) {
		guard.requireRosterMember(clubId, accountId);
		return programs.openIn(clubId);
	}

}
