package com.clubee.server.modules.audit.service;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.FieldErrors;
import com.clubee.server.common.export.ExportDocument;
import com.clubee.server.common.export.ExportFormat;
import com.clubee.server.common.export.ExportSheet;
import com.clubee.server.common.export.ExportedFile;
import com.clubee.server.common.export.ReportExporter;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.response.Pages;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.common.text.SearchText;
import com.clubee.server.modules.audit.api.AuditObjectType;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.audit.dto.AuditLogEntryResponse;
import com.clubee.server.modules.audit.dto.PersonRefResponse;
import com.clubee.server.modules.audit.entity.AuditLog;
import com.clubee.server.modules.audit.repository.AuditLogRepository;
import com.clubee.server.modules.club.api.ClubSnapshot;
import jakarta.persistence.criteria.Predicate;
import java.text.Collator;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuditLogService {

	static final int PAGE_SIZE = 50;

	static final String EXPORT_NAME = "Nhật ký thao tác";

	private static final Sort ORDER = Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("seq"));

	private static final DateTimeFormatter MOMENT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy")
		.withZone(ClockConfig.ZONE);

	private final AuditGate gate;

	private final AuditLogRepository repository;

	private final AuditTrail auditTrail;

	private final ReportExporter exporter;

	private final Clock clock;

	@Transactional(readOnly = true)
	public PageResponse<AuditLogEntryResponse> list(UUID clubId, UUID accountId, AuditLogFilter filter, int page,
		int size) {
		gate.enter(clubId, accountId);
		Specification<AuditLog> specification = specificationOf(clubId, filter);
		int pageSize = size <= 0 ? PAGE_SIZE : size;
		return PageResponse.from(repository.findAll(specification, Pages.request(page, pageSize, ORDER))
			.map(AuditLogService::toEntry));
	}

	@Transactional(readOnly = true)
	public List<PersonRefResponse> actors(UUID clubId, UUID accountId, String q) {
		gate.enter(clubId, accountId);
		String keyword = SearchText.normalize(q);
		Collator collator = Collator.getInstance(Locale.of("vi"));
		return repository.findActors(clubId).stream()
			.map(row -> new PersonRefResponse(row.getActorId(), row.getActorName()))
			.filter(person -> keyword.isEmpty() || SearchText.normalize(person.fullName()).contains(keyword))
			.sorted(Comparator.comparing(PersonRefResponse::fullName, collator).thenComparing(PersonRefResponse::id))
			.toList();
	}

	@Transactional
	public ExportedFile export(UUID clubId, UUID accountId, String format, AuditLogFilter filter) {
		ClubSnapshot club = gate.enter(clubId, accountId);
		Optional<ExportFormat> exportFormat = ExportFormat.parse(format);
		new FieldErrors().addIf(exportFormat.isEmpty(), "format", "validation.export.format").throwIfAny();
		List<AuditLog> logs = repository.findAll(specificationOf(clubId, filter), ORDER);
		String range = present(filter.from()) || present(filter.to())
			? "Từ " + orEllipsis(filter.from()) + " đến " + orEllipsis(filter.to())
			: "Mọi thời điểm";
		ExportDocument document = new ExportDocument(EXPORT_NAME + " " + club.name(),
			range + " - " + logs.size() + " dòng", "nhat-ky-" + slugOr(club.name()), List.of(sheetOf(logs)));
		ExportedFile file = exporter.export(document, exportFormat.orElseThrow(), LocalDate.now(clock));
		auditTrail.recordExport(accountId, clubId, EXPORT_NAME, exportFormat.orElseThrow(), logs.size());
		return file;
	}

	static ExportSheet sheetOf(List<AuditLog> logs) {
		List<List<Object>> rows = logs.stream()
			.map(log -> Arrays.<Object>asList(MOMENT.format(log.getOccurredAt()), log.getActorName(),
				AuditLabels.action(log.getAction()),
				AuditLabels.objectType(log.getObjectType()) + ": " + log.getObjectLabel(),
				AuditLabels.changes(log.getObjectType(), log.getNames(), log.getBefore(), log.getAfter()),
				log.getReason()))
			.toList();
		return new ExportSheet("Nhật ký", List.of("Thời điểm", "Người làm", "Thao tác", "Đối tượng", "Thay đổi",
			"Lý do"), rows);
	}

	private static Specification<AuditLog> specificationOf(UUID clubId, AuditLogFilter filter) {
		FieldErrors errors = new FieldErrors();
		Optional<AuditObjectType> objectType = Arrays.stream(AuditObjectType.values())
			.filter(type -> type.name().equals(filter.objectType()))
			.findFirst();
		errors.addIf(present(filter.objectType()) && objectType.isEmpty(), "objectType",
			"validation.audit.objectType");
		Optional<LocalDate> from = QueryParams.date(filter.from());
		Optional<LocalDate> to = QueryParams.date(filter.to());
		errors.addIf(present(filter.from()) && from.isEmpty(), "from", "validation.report.from");
		errors.addIf(present(filter.to()) && to.isEmpty(), "to", "validation.report.to");
		errors.addIf(from.isPresent() && to.isPresent() && from.get().isAfter(to.get()), "to",
			"validation.report.toBeforeFrom");
		errors.throwIfAny();
		boolean actorFiltered = present(filter.actorId());
		Optional<UUID> actorId = QueryParams.uuid(filter.actorId());
		String objectId = present(filter.objectId()) ? filter.objectId() : null;
		return (root, query, builder) -> {
			List<Predicate> predicates = new ArrayList<>();
			predicates.add(builder.equal(root.get("clubId"), clubId));
			if (actorFiltered) {
				predicates.add(actorId.map(id -> builder.equal(root.get("actorId"), id)).orElse(builder.disjunction()));
			}
			objectType.ifPresent(type -> predicates.add(builder.equal(root.get("objectType"), type)));
			if (objectId != null) {
				predicates.add(builder.equal(root.get("objectId"), objectId));
			}
			from.ifPresent(day -> predicates.add(builder.greaterThanOrEqualTo(root.get("occurredAt"),
				day.atStartOfDay(ClockConfig.ZONE).toInstant())));
			to.ifPresent(day -> predicates.add(builder.lessThan(root.get("occurredAt"),
				day.plusDays(1).atStartOfDay(ClockConfig.ZONE).toInstant())));
			return builder.and(predicates.toArray(Predicate[]::new));
		};
	}

	private static AuditLogEntryResponse toEntry(AuditLog log) {
		return new AuditLogEntryResponse(log.getId(), log.getOccurredAt(),
			new PersonRefResponse(log.getActorId(), log.getActorName()), log.getAction(), log.getObjectType(),
			log.getObjectId(), log.getObjectLabel(), log.getBefore(), log.getAfter(), log.getReason(), log.getNames());
	}

	private static boolean present(String value) {
		return value != null && !value.isBlank();
	}

	private static String orEllipsis(String value) {
		return present(value) ? value.strip() : "…";
	}

	private static String slugOr(String clubName) {
		String slug = SearchText.slug(clubName);
		return slug.isEmpty() ? "clb" : slug;
	}

}
