package com.clubee.server.modules.finance.service;

import com.clubee.server.modules.file.api.StoredFileView;
import com.clubee.server.modules.finance.dto.AdvanceClosureResponse;
import com.clubee.server.modules.finance.dto.AdvanceDetailResponse;
import com.clubee.server.modules.finance.dto.AdvanceLineResponse;
import com.clubee.server.modules.finance.dto.AdvanceSummaryResponse;
import com.clubee.server.modules.finance.dto.FileRefResponse;
import com.clubee.server.modules.finance.dto.PersonRefResponse;
import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.AdvanceLine;
import com.clubee.server.modules.finance.entity.FinanceAttachment;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.repository.AdvanceLineRepository;
import com.clubee.server.modules.finance.repository.FinanceAttachmentRepository;
import com.clubee.server.modules.finance.repository.FundRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class AdvanceViews {

	private final FundRepository fundRepository;

	private final AdvanceLineRepository lineRepository;

	private final FinanceAttachmentRepository attachmentRepository;

	private final FinanceViews views;

	private final FundEvents fundEvents;

	private final Clock clock;

	List<AdvanceSummaryResponse> summaries(FinanceViewer viewer, List<Advance> advances) {
		Map<UUID, Fund> funds = fundsOf(advances);
		Map<UUID, String> fundNames = fundEvents.namesOf(funds.values());
		Map<UUID, PersonRefResponse> people = views.people(advances.stream().map(Advance::getRequesterId).toList());
		LocalDate today = LocalDate.now(clock);
		return advances.stream().map(advance -> {
			Fund fund = funds.get(advance.getFundId());
			return new AdvanceSummaryResponse(advance.getId(), advance.getFundId(), fundNames.get(fund.getId()),
				people.get(advance.getRequesterId()), advance.getAmount(), advance.getPurpose(), advance.getCategory(),
				advance.getSettleBy(), advance.getStatus(), advance.overdueOn(today), advance.getCreatedAt(),
				AdvanceActions.needsAction(AdvanceActions.of(viewer, advance, fund)));
		}).toList();
	}

	AdvanceDetailResponse detail(FinanceViewer viewer, Advance advance) {
		Fund fund = fundRepository.findByIdAndClubId(advance.getFundId(), advance.getClubId()).orElseThrow();
		List<AdvanceLine> lines = lineRepository.findByAdvanceId(advance.getId()).stream()
			.sorted(Comparator.comparing(AdvanceLine::getSubmittedAt).thenComparing(AdvanceLine::getCreatedAt)
				.reversed())
			.toList();
		Map<UUID, PersonRefResponse> people = views.people(Stream.concat(
			Stream.of(advance.getRequesterId(), advance.getApproverId(), advance.getDisbursedBy(),
				advance.getClosedBy()),
			lines.stream().map(AdvanceLine::getDecidedBy)).toList());
		List<FinanceAttachment> attachments = lines.isEmpty() ? List.of()
			: attachmentRepository.findByAdvanceLineIdIn(lines.stream().map(AdvanceLine::getId).toList());
		Map<UUID, StoredFileView> files = views.filesOf(attachments);
		Map<UUID, List<FileRefResponse>> filesByLine = attachments.stream()
			.collect(Collectors.groupingBy(FinanceAttachment::getAdvanceLineId,
				Collectors.mapping(attachment -> FinanceViews.fileRef(attachment.getFileId(),
					files.get(attachment.getFileId())), Collectors.toList())));
		List<AdvanceLineResponse> lineResponses = lines.stream()
			.map(line -> new AdvanceLineResponse(line.getId(), line.getAmount(), line.getDescription(),
				line.getSpentOn(), filesByLine.getOrDefault(line.getId(), List.of()), line.getStatus(),
				line.getSubmittedAt(), personOrNull(people, line.getDecidedBy()), line.getDecidedAt(), line.getNote()))
			.toList();
		AdvanceClosureResponse closure = advance.getClosureKind() == null ? null
			: new AdvanceClosureResponse(advance.getClosureKind(), advance.getClosureAmount(), advance.getClosureTxId(),
				people.get(advance.getClosedBy()), advance.getClosedAt());
		List<String> actions = AdvanceActions.of(viewer, advance, fund);
		return new AdvanceDetailResponse(advance.getId(), advance.getFundId(), fundEvents.nameOf(fund),
			people.get(advance.getRequesterId()), advance.getAmount(), advance.getPurpose(), advance.getCategory(),
			advance.getSettleBy(), advance.getStatus(), advance.overdueOn(LocalDate.now(clock)), advance.getCreatedAt(),
			AdvanceActions.needsAction(actions), personOrNull(people, advance.getApproverId()), advance.getDecidedAt(),
			advance.getRejectionReason(), personOrNull(people, advance.getDisbursedBy()), advance.getDisbursedOn(),
			advance.getDisbursementTxId(), lineResponses, advance.getConfirmedAmount(), closure, actions,
			advance.getVersion());
	}

	private static PersonRefResponse personOrNull(Map<UUID, PersonRefResponse> people, UUID accountId) {
		return accountId == null ? null : people.get(accountId);
	}

	private Map<UUID, Fund> fundsOf(List<Advance> advances) {
		if (advances.isEmpty()) {
			return Map.of();
		}
		return fundRepository.findByIdIn(advances.stream().map(Advance::getFundId).collect(Collectors.toSet()))
			.stream()
			.collect(Collectors.toMap(Fund::getId, Function.identity()));
	}

}
