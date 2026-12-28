package com.clubee.server.modules.roster.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.FieldErrorDetail;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.member.api.MainDepartment;
import com.clubee.server.modules.member.api.MembershipChange;
import com.clubee.server.modules.member.api.MembershipLedger;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.member.api.MembershipRecords;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.org.api.DepartmentView;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.StandingPosition;
import com.clubee.server.modules.org.api.StandingPositions;
import com.clubee.server.modules.roster.dto.DepartmentRefResponse;
import com.clubee.server.modules.roster.dto.DepartmentTransferRequest;
import com.clubee.server.modules.roster.dto.DepartmentTransferResponse;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

@Service
@RequiredArgsConstructor
public class DepartmentTransferService {

	static final int MAX = 50;

	private final RosterGate gate;

	private final MembershipRecords records;

	private final MembershipLedger ledger;

	private final DepartmentQuery departments;

	private final StandingPositions positions;

	private final MemberContexts contexts;

	private final MemberAudit audit;

	private final MemberNotices notices;

	private final Clock clock;

	record Row(String membershipId, long version) {
	}

	@Transactional
	public DepartmentTransferResponse transfer(String clubId, UUID actorId, DepartmentTransferRequest request) {
		RosterViewer viewer = gate.enterForWrite(clubId, actorId);
		RosterGate.require(viewer, Permission.MEM_10, "error.member.forbidden.transfer");
		List<Row> rows = rowsOf(request.members());
		DepartmentView target = targetOf(viewer, request.toDepartmentId(), rows);
		List<MembershipRecord> members = rows.stream()
			.map(row -> gate.requireMember(viewer, row.membershipId()))
			.toList();
		MemberContext context = contexts.load(viewer,
			members.stream().map(MembershipRecord::accountId).collect(Collectors.toSet()));
		requireCurrent(rows, members, context);
		requireTransferable(viewer, target, members, context);
		MembershipChange change = MemberDepartures.change(actorId, null, clock);
		List<MembershipRecord> moved = members.stream().map(member -> {
			MembershipRecord after = ledger.transfer(member.id(), new MainDepartment(target.id(), target.name()), change);
			audit.transferred(member, actorId, context.department(member.mainDepartmentId()), target.name());
			return after;
		}).toList();
		notices.transferred(viewer.club(), members.stream().map(MembershipRecord::accountId).toList(), target.name(),
			actorId);
		return new DepartmentTransferResponse(new DepartmentRefResponse(target.id(), target.name()),
			moved.stream().map(contexts.load(viewer, context.profiles().keySet())::summary).toList());
	}

	static List<Row> rowsOf(JsonNode members) {
		List<Row> rows = new ArrayList<>();
		List<FieldErrorDetail> errors = new ArrayList<>();
		for (int index = 0; members != null && members.isArray() && index < members.size(); index++) {
			JsonNode row = members.get(index);
			JsonNode id = row.path("membershipId");
			JsonNode version = row.path("version");
			if (id.isString() && version.isIntegralNumber() && version.canConvertToLong()) {
				rows.add(new Row(id.stringValue(), version.longValue()));
			}
			else {
				errors.add(at(index, "Mỗi dòng cần mã tư cách và version."));
			}
		}
		if (!errors.isEmpty()) {
			throw invalid(errors);
		}
		return rows;
	}

	private DepartmentView targetOf(RosterViewer viewer, String departmentId, List<Row> rows) {
		List<FieldErrorDetail> errors = new ArrayList<>();
		DepartmentView target = QueryParams.uuid(departmentId)
			.flatMap(id -> departments.findActive(viewer.clubId()).stream()
				.filter(department -> department.id().equals(id))
				.findFirst())
			.orElse(null);
		if (target == null) {
			errors.add(new FieldErrorDetail("toDepartmentId", "Chọn một ban đang hoạt động của CLB."));
		}
		if (rows.isEmpty() || rows.size() > MAX) {
			errors.add(new FieldErrorDetail("members", "Chọn từ 1 đến " + MAX + " người mỗi lần."));
		}
		Set<String> distinct = new HashSet<>();
		rows.forEach(row -> distinct.add(row.membershipId().toLowerCase()));
		if (distinct.size() != rows.size()) {
			errors.add(new FieldErrorDetail("members", "Mỗi người chỉ chọn một lần."));
		}
		if (!errors.isEmpty()) {
			throw invalid(errors);
		}
		return target;
	}

	private static void requireCurrent(List<Row> rows, List<MembershipRecord> members, MemberContext context) {
		List<Integer> stale = indexes(members.size(),
			index -> rows.get(index).version() != members.get(index).version());
		if (!stale.isEmpty()) {
			throw new BusinessException(ErrorCode.VERSION_CONFLICT)
				.withDetail("error.member.transfer.stale", namesAt(stale, members, context))
				.withErrors(stale.stream().map(index -> at(index, "Dữ liệu đã thay đổi.")).toList());
		}
	}

	private void requireTransferable(RosterViewer viewer, DepartmentView target, List<MembershipRecord> members,
		MemberContext context) {
		List<Integer> left = indexes(members.size(), index -> !members.get(index).status().onRoster());
		if (!left.isEmpty()) {
			throw new BusinessException(ErrorCode.INVALID_TRANSITION)
				.withDetail("error.member.transfer.left", namesAt(left, members, context));
		}
		List<StandingPosition> open = positions.findOpen(viewer.clubId());
		List<String> holding = members.stream()
			.flatMap(member -> open.stream()
				.filter(position -> position.accountId().equals(member.accountId())
					&& position.departmentId() != null
					&& position.departmentId().equals(member.mainDepartmentId()))
				.map(position -> context.nameOf(member.accountId()) + " (" + position.title() + ")"))
			.toList();
		if (!holding.isEmpty()) {
			throw new BusinessException(ErrorCode.HOLDS_DEPARTMENT_POSITION, String.join(", ", holding));
		}
		List<Integer> already = indexes(members.size(),
			index -> target.id().equals(members.get(index).mainDepartmentId()));
		if (!already.isEmpty()) {
			throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.member.transfer.already")
				.withErrors(already.stream()
					.map(index -> at(index, context.nameOf(members.get(index).accountId()) + " đã thuộc ban "
						+ target.name() + "."))
					.toList());
		}
	}

	private static List<Integer> indexes(int size, Predicate<Integer> matches) {
		return IntStream.range(0, size).boxed().filter(matches).toList();
	}

	private static String namesAt(List<Integer> indexes, List<MembershipRecord> members, MemberContext context) {
		return indexes.stream().map(index -> context.nameOf(members.get(index).accountId()))
			.collect(Collectors.joining(", "));
	}

	private static FieldErrorDetail at(int index, String message) {
		return new FieldErrorDetail("members[" + index + "]", message);
	}

	private static BusinessException invalid(List<FieldErrorDetail> errors) {
		return new BusinessException(ErrorCode.VALIDATION).withDetail("error.member.transfer.validation")
			.withErrors(errors);
	}

}
