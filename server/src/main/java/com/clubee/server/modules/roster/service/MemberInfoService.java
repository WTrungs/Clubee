package com.clubee.server.modules.roster.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.FieldErrorDetail;
import com.clubee.server.modules.event.api.MemberEventDuties;
import com.clubee.server.modules.member.api.MemberInfo;
import com.clubee.server.modules.member.api.MemberInfoEntry;
import com.clubee.server.modules.member.api.MemberInfoField;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipLedger;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.member.api.MembershipRecords;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.StandingPositions;
import com.clubee.server.modules.roster.dto.MemberDetailResponse;
import com.clubee.server.modules.roster.dto.UpdateMemberInfoRequest;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

@Service
@RequiredArgsConstructor
public class MemberInfoService {

	static final int DISPLAY_TITLE_MAX = 60;

	static final int INTERNAL_NOTE_MAX = 1000;

	private static final String MISSING_FIELD = "Thiếu trường này trong yêu cầu.";

	private final RosterGate gate;

	private final MemberRanks ranks;

	private final MembershipRecords records;

	private final MembershipLedger ledger;

	private final StandingPositions positions;

	private final MemberEventDuties eventDuties;

	private final MemberDetailService details;

	private final MemberAudit audit;

	private final Clock clock;

	@Transactional
	public MemberDetailResponse update(String clubId, UUID actorId, String membershipId,
		UpdateMemberInfoRequest request) {
		RosterViewer viewer = gate.enterForWrite(clubId, actorId);
		RosterGate.require(viewer, Permission.MEM_06, "error.member.forbidden.editInfo");
		MembershipRecord member = gate.requireMember(viewer, membershipId);
		if (!viewer.is(member.accountId())) {
			ranks.requireOutranks(viewer, Permission.MEM_06, member.accountId(), "error.member.level.editInfo");
		}
		RosterGate.requireVersion(versionOf(request.version()), member.version(),
			"error.member.versionConflict");
		if (member.status() == MemberStatus.LEFT) {
			throw new BusinessException(ErrorCode.MEMBER_LEFT);
		}
		List<MemberInfoEntry> changes = ledger.updateInfo(member.id(), validated(viewer, member, request), actorId,
			Instant.now(clock));
		if (!changes.isEmpty()) {
			audit.infoUpdated(member, actorId, changes);
		}
		return details.detail(viewer, gate.requireMember(viewer, membershipId));
	}

	private MemberInfo validated(RosterViewer viewer, MembershipRecord member, UpdateMemberInfoRequest request) {
		List<FieldErrorDetail> errors = new ArrayList<>();
		requirePresent(errors, MemberInfoField.DISPLAY_TITLE, request.displayTitle());
		requirePresent(errors, MemberInfoField.INTERNAL_NOTE, request.internalNote());
		requirePresent(errors, MemberInfoField.JOINED_ON, request.joinedOn());
		throwIfAny(errors);
		String displayTitle = textOf(request.displayTitle());
		String internalNote = textOf(request.internalNote());
		String joinedOn = textOf(request.joinedOn());
		if (displayTitle.length() > DISPLAY_TITLE_MAX) {
			errors.add(error(MemberInfoField.DISPLAY_TITLE, "Chức danh tối đa " + DISPLAY_TITLE_MAX + " ký tự."));
		}
		if (internalNote.length() > INTERNAL_NOTE_MAX) {
			errors.add(error(MemberInfoField.INTERNAL_NOTE, "Ghi chú tối đa " + INTERNAL_NOTE_MAX + " ký tự."));
		}
		if (!joinedOn.equals(member.joinedOn().toString())) {
			ruleOf(viewer, member).violation(joinedOn)
				.ifPresent(message -> errors.add(error(MemberInfoField.JOINED_ON, message)));
		}
		throwIfAny(errors);
		return new MemberInfo(displayTitle.isEmpty() ? null : displayTitle,
			internalNote.isEmpty() ? null : internalNote, LocalDate.parse(joinedOn));
	}

	private JoinedOnRule ruleOf(RosterViewer viewer, MembershipRecord member) {
		LocalDate previousLeftOn = records.findByPerson(viewer.clubId(), member.accountId()).stream()
			.filter(other -> !other.id().equals(member.id()) && other.hasJoined() && other.leftOn() != null)
			.map(MembershipRecord::leftOn)
			.max(Comparator.naturalOrder())
			.orElse(null);
		LocalDate firstPositionOn = positions.firstStartOf(viewer.clubId(), member.accountId(), previousLeftOn,
			eventDuties.coHostSubcommitteesOf(member.accountId())).orElse(null);
		return new JoinedOnRule(LocalDate.now(clock), viewer.club().foundedOn(), previousLeftOn, firstPositionOn);
	}

	private static void requirePresent(List<FieldErrorDetail> errors, MemberInfoField field, JsonNode value) {
		if (value == null) {
			errors.add(error(field, MISSING_FIELD));
		}
	}

	private static void throwIfAny(List<FieldErrorDetail> errors) {
		if (!errors.isEmpty()) {
			throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.member.validation.info")
				.withErrors(errors);
		}
	}

	private static FieldErrorDetail error(MemberInfoField field, String message) {
		return new FieldErrorDetail(field.key(), message);
	}

	private static String textOf(JsonNode value) {
		return value.isString() ? value.stringValue().strip() : "";
	}

	private static Long versionOf(JsonNode value) {
		return value != null && value.isIntegralNumber() && value.canConvertToLong() ? value.longValue() : null;
	}

}
