package com.clubee.server.modules.org.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.dto.PermissionGroupRequest;
import com.clubee.server.modules.org.dto.PermissionGroupResponse;
import com.clubee.server.modules.org.entity.PermissionGroup;
import com.clubee.server.modules.org.repository.PermissionGroupRepository;
import com.clubee.server.modules.report.api.AuditEntry;
import com.clubee.server.modules.report.api.AuditLog;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.text.Collator;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class PermissionGroupService {
	private final OrgMutationAccess access;
	private final PermissionGroupRepository groups;
	private final PermissionCatalog catalog;
	private final AccountDirectory accounts;
	private final AuditLog audit;
	private final JsonMapper json;
	private final Validator validator;
	private final Clock clock;

	@Transactional(readOnly = true)
	public List<PermissionGroupResponse> list(UUID clubId, UUID actorId) {
		var grants = access.read(clubId, actorId, "ORG-04");
		var collator = Collator.getInstance(Locale.forLanguageTag("vi-VN"));
		return groups.findByClubIdAndArchivedAtIsNull(clubId).stream()
			.sorted((first, second) -> collator.compare(first.getName(), second.getName()))
			.map(group -> response(group, grants)).toList();
	}

	@Transactional
	public PermissionGroupResponse create(UUID clubId, UUID actorId, PermissionGroupRequest request) {
		var grants = access.require(clubId, actorId, "ORG-08");
		validate(clubId, null, request, Set.of(), grants);
		var group = groups.saveAndFlush(PermissionGroup.create(clubId, request.name(), json.writeValueAsString(request.permissions().stream().distinct().sorted().toList()), actorId));
		record(group, actorId, "CREATE_PERMISSION_GROUP", null, snapshot(group));
		return response(group, grants);
	}

	@Transactional
	public PermissionGroupResponse update(UUID clubId, UUID actorId, UUID groupId, PermissionGroupRequest request) {
		var grants = access.require(clubId, actorId, "ORG-09");
		var group = find(clubId, groupId);
		if (request.version() == null) throw new BusinessException(ErrorCode.VALIDATION).withFieldError("version", "validation.version.required");
		OrgMutationAccess.version(request.version(), group.getVersion());
		validate(clubId, groupId, request, Set.copyOf(codes(group)), grants);
		String before = snapshot(group);
		group.change(request.name(), json.writeValueAsString(request.permissions().stream().distinct().sorted().toList()));
		groups.saveAndFlush(group);
		record(group, actorId, "UPDATE_PERMISSION_GROUP", before, snapshot(group));
		return response(group, grants);
	}

	@Transactional
	public void archive(UUID clubId, UUID actorId, UUID groupId, Long version) {
		access.require(clubId, actorId, "ORG-10");
		var group = find(clubId, groupId);
		OrgMutationAccess.version(version, group.getVersion());
		String before = snapshot(group);
		group.archive(Instant.now(clock));
		groups.saveAndFlush(group);
		record(group, actorId, "ARCHIVE_PERMISSION_GROUP", before, null);
	}

	private void validate(UUID clubId, UUID except, PermissionGroupRequest request, Set<String> old, ClubPermissionResult grants) {
		var violations = validator.validate(request);
		if (!violations.isEmpty()) throw new ConstraintViolationException(violations);
		Collator collator = Collator.getInstance(Locale.forLanguageTag("vi-VN"));
		collator.setStrength(Collator.PRIMARY);
		if (groups.findByClubIdAndArchivedAtIsNull(clubId).stream().anyMatch(group -> !group.getId().equals(except) && collator.compare(group.getName(), request.name()) == 0)) {
			throw new BusinessException(ErrorCode.VALIDATION).withFieldError("name", "validation.role.nameTaken");
		}
		Set<String> requested = Set.copyOf(request.permissions());
		Set<String> changed = new HashSet<>(requested);
		changed.addAll(old);
		Set<String> same = new HashSet<>(requested);
		same.retainAll(old);
		changed.removeAll(same);
		if (requested.stream().anyMatch(code -> catalog.find(code).isEmpty()) || !grants.roleIdsByPermission().keySet().containsAll(changed)) {
			throw new BusinessException(ErrorCode.VALIDATION).withFieldError("permissions", "validation.role.permissions");
		}
	}

	private PermissionGroup find(UUID clubId, UUID groupId) {
		return groups.findByClubIdAndIdAndArchivedAtIsNull(clubId, groupId).orElseThrow(() -> new BusinessException(ErrorCode.GROUP_NOT_FOUND));
	}

	private List<String> codes(PermissionGroup group) {
		return List.of(json.readValue(group.getPermissionCodes(), String[].class));
	}

	private String snapshot(PermissionGroup group) {
		return json.writeValueAsString(Map.of("name", group.getName(), "permissions", codes(group)));
	}

	private void record(PermissionGroup group, UUID actorId, String action, String before, String after) {
		audit.record(new AuditEntry(group.getClubId(), actorId, action, "PERMISSION_GROUP", group.getId(), null, before, after));
	}

	private PermissionGroupResponse response(PermissionGroup group, ClubPermissionResult grants) {
		var actions = new ArrayList<String>();
		if (grants.roleIdsByPermission().containsKey("ORG-09")) actions.add("EDIT");
		if (grants.roleIdsByPermission().containsKey("ORG-10")) actions.add("DELETE");
		var codes = codes(group);
		return new PermissionGroupResponse(group.getId(), group.getName(), codes, accounts.namesOf(List.of(group.getCreatedBy())).get(group.getCreatedBy()),
			group.getCreatedAt(), List.copyOf(actions), codes.stream().filter(grants.roleIdsByPermission()::containsKey).toList(), group.getVersion());
	}
}
