package com.clubee.server.modules.roster.controller;

import com.clubee.server.common.export.ExportResponses;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.roster.dto.MemberDetailResponse;
import com.clubee.server.modules.roster.dto.MemberFacetsResponse;
import com.clubee.server.modules.roster.dto.MemberFilter;
import com.clubee.server.modules.roster.dto.MemberSummaryResponse;
import com.clubee.server.modules.roster.dto.UpdateMemberInfoRequest;
import com.clubee.server.modules.roster.service.MemberDetailService;
import com.clubee.server.modules.roster.service.MemberExportService;
import com.clubee.server.modules.roster.service.MemberInfoService;
import com.clubee.server.modules.roster.service.MemberListService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}/members")
@RequiredArgsConstructor
public class MemberController {

	private final MemberListService listService;

	private final MemberDetailService detailService;

	private final MemberInfoService infoService;

	private final MemberExportService exportService;

	@GetMapping
	PageResponse<MemberSummaryResponse> list(@AuthenticationPrincipal CurrentUser user, @PathVariable String clubId,
		@RequestParam(required = false) String q, @RequestParam(required = false) List<String> status,
		@RequestParam(required = false) String departmentId, @RequestParam(required = false) String role,
		@RequestParam(required = false) String joinYear, @RequestParam(defaultValue = "0") int page,
		@RequestParam(defaultValue = "50") int size) {
		return listService.list(clubId, user.id(), new MemberFilter(q, status, departmentId, role, joinYear), page,
			size);
	}

	@GetMapping("/facets")
	MemberFacetsResponse facets(@AuthenticationPrincipal CurrentUser user, @PathVariable String clubId) {
		return listService.facets(clubId, user.id());
	}

	@GetMapping("/export")
	ResponseEntity<byte[]> export(@AuthenticationPrincipal CurrentUser user, @PathVariable String clubId,
		@RequestParam(required = false) String format, @RequestParam(required = false) String q,
		@RequestParam(required = false) List<String> status, @RequestParam(required = false) String departmentId,
		@RequestParam(required = false) String role, @RequestParam(required = false) String joinYear) {
		return ExportResponses.attachment(exportService.export(clubId, user.id(), format,
			new MemberFilter(q, status, departmentId, role, joinYear)));
	}

	@GetMapping("/{membershipId}")
	MemberDetailResponse find(@AuthenticationPrincipal CurrentUser user, @PathVariable String clubId,
		@PathVariable String membershipId) {
		return detailService.find(clubId, user.id(), membershipId);
	}

	@PatchMapping("/{membershipId}")
	MemberDetailResponse updateInfo(@AuthenticationPrincipal CurrentUser user, @PathVariable String clubId,
		@PathVariable String membershipId, @RequestBody UpdateMemberInfoRequest request) {
		return infoService.update(clubId, user.id(), membershipId, request);
	}

}
