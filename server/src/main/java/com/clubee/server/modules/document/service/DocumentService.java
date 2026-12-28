package com.clubee.server.modules.document.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.modules.document.dto.DocumentDetailResponse;
import com.clubee.server.modules.document.dto.DocumentFacetsResponse;
import com.clubee.server.modules.document.dto.DocumentHiddenInfo;
import com.clubee.server.modules.document.dto.DocumentOwnerRef;
import com.clubee.server.modules.document.dto.DocumentPersonRef;
import com.clubee.server.modules.document.dto.DocumentSummaryResponse;
import com.clubee.server.modules.document.dto.DocumentTermRef;
import com.clubee.server.modules.document.dto.DocumentVersionResponse;
import com.clubee.server.modules.document.dto.DownloadedDocumentFile;
import com.clubee.server.modules.document.dto.HideDocumentRequest;
import com.clubee.server.modules.document.dto.RestoreDocumentRequest;
import com.clubee.server.modules.document.entity.ClubDocument;
import com.clubee.server.modules.document.entity.DocumentOwnerType;
import com.clubee.server.modules.document.entity.DocumentSearchText;
import com.clubee.server.modules.document.entity.DocumentTag;
import com.clubee.server.modules.document.entity.DocumentVersion;
import com.clubee.server.modules.document.entity.DocumentVisibility;
import com.clubee.server.modules.document.repository.ClubDocumentRepository;
import com.clubee.server.modules.document.repository.DocumentTagRepository;
import com.clubee.server.modules.document.repository.DocumentVersionRepository;
import com.clubee.server.modules.event.api.EventScopeInfo;
import com.clubee.server.modules.event.api.EventTaskScopeProvider;
import com.clubee.server.modules.file.api.FileCategory;
import com.clubee.server.modules.file.api.FileStorage;
import com.clubee.server.modules.file.api.StoredFileContent;
import com.clubee.server.modules.org.api.DepartmentView;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermView;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class DocumentService {

	private static final long MAX_FILE_BYTES = 15L * 1024 * 1024;

	private static final int TITLE_MIN = 3;

	private static final int TITLE_MAX = 150;

	private static final int DESC_MAX = 1000;

	private static final int NOTE_MIN = 5;

	private static final int NOTE_MAX = 500;

	private static final int TAGS_MAX = 10;

	private static final int TAG_LEN_MAX = 30;

	private static final byte[] PNG_SIG = new byte[] { (byte) 0x89, 0x50, 0x4E, 0x47 };

	private static final byte[] JPEG_SIG = new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF };

	private static final byte[] PDF_SIG = new byte[] { 0x25, 0x50, 0x44, 0x46 };

	private static final byte[] ZIP_SIG = new byte[] { 0x50, 0x4B, 0x03, 0x04 };

	private static final Map<String, String> ALLOWED_EXTENSIONS = Map.of(
		".jpg", "image/jpeg",
		".jpeg", "image/jpeg",
		".png", "image/png",
		".pdf", "application/pdf",
		".docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
		".xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
		".pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation");

	private final ClubDocumentRepository documentRepository;

	private final DocumentTagRepository tagRepository;

	private final DocumentVersionRepository versionRepository;

	private final FileStorage fileStorage;

	private final TermApi termApi;

	private final EventTaskScopeProvider eventScopeProvider;

	private final DocumentGuard guard;

	private final Clock clock;

	@Transactional(readOnly = true)
	public List<DocumentOwnerRef> listScopes(UUID clubId, UUID accountId) {
		guard.requireRosterMember(clubId, accountId);
		if (!guard.isActiveMember(clubId, accountId)) {
			return List.of();
		}
		List<DocumentOwnerRef> scopes = new ArrayList<>();
		guard.standingOf(clubId, accountId).ifPresent(standing -> {
			if (standing.has(Permission.DOC_01)) {
				scopes.add(new DocumentOwnerRef("CLUB", null, "Toàn CLB"));
			}
			guard.departmentsFor(standing).forEach(department -> scopes.add(
				ownerRef(DocumentOwnerType.DEPARTMENT, department.id(), department.name())));
		});
		for (EventScopeInfo info : eventScopeProvider.listManagedEvents(clubId, accountId, Permission.DOC_01)) {
			if (!info.readOnly()) {
				scopes.add(ownerRef(DocumentOwnerType.EVENT, info.eventId(), info.eventName()));
			}
		}
		return scopes;
	}

	private static DocumentOwnerRef ownerRefOf(ClubDocument doc) {
		return ownerRef(doc.getOwnerType(), doc.getOwnerId(), doc.getOwnerName());
	}

	private static DocumentOwnerRef ownerRef(DocumentOwnerType type, UUID id, String name) {
		String label = switch (type) {
			case CLUB -> name;
			case DEPARTMENT -> "Ban " + name;
			case EVENT -> "Sự kiện " + name;
		};
		return new DocumentOwnerRef(type.name(), id, label);
	}

	@Transactional(readOnly = true)
	public PageResponse<DocumentSummaryResponse> list(
			UUID clubId,
			UUID viewerId,
			String q,
			boolean hidden,
			String tag,
			UUID termId,
			String ownerTypeRaw,
			UUID ownerId,
			int page,
			int size) {
		guard.requireRosterMember(clubId, viewerId);
		if (hidden && !guard.seesHidden(clubId, viewerId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.document.forbidden.hidden");
		}
		List<ClubDocument> visible = visibleDocuments(clubId, viewerId, hidden);
		Map<UUID, List<String>> tagsByDoc = tagsMapOf(visible);

		String keyword = q == null ? "" : DocumentSearchText.normalize(q);
		String tagFilter = tag == null ? "" : tag.strip();
		DocumentOwnerType ownerType = parseOwnerType(ownerTypeRaw);

		List<ClubDocument> filtered = new ArrayList<>();
		for (ClubDocument doc : visible) {
			if (!keyword.isEmpty() && !doc.getSearchText().contains(keyword)) {
				continue;
			}
			if (!tagFilter.isEmpty()) {
				List<String> docTags = tagsByDoc.getOrDefault(doc.getId(), List.of());
				if (docTags.stream().noneMatch(t -> t.equalsIgnoreCase(tagFilter))) {
					continue;
				}
			}
			if (termId != null && !termId.equals(doc.getTermId())) {
				continue;
			}
			if (ownerType != null && doc.getOwnerType() != ownerType) {
				continue;
			}
			if (ownerId != null && !ownerId.equals(doc.getOwnerId())) {
				continue;
			}
			filtered.add(doc);
		}

		int safePage = Math.max(0, page);
		int safeSize = Math.clamp(size, 1, 100);
		int total = filtered.size();
		int from = Math.min(safePage * safeSize, total);
		int to = Math.min(from + safeSize, total);
		int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);

		List<DocumentSummaryResponse> content = filtered.subList(from, to).stream()
			.map(doc -> toSummary(doc, tagsByDoc.getOrDefault(doc.getId(), List.of()), viewerId))
			.toList();
		return new PageResponse<>(content, safePage, safeSize, total, totalPages);
	}

	@Transactional(readOnly = true)
	public DocumentFacetsResponse facets(UUID clubId, UUID viewerId, boolean hidden) {
		guard.requireRosterMember(clubId, viewerId);
		if (hidden && !guard.seesHidden(clubId, viewerId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.document.forbidden.hidden");
		}
		List<ClubDocument> visible = visibleDocuments(clubId, viewerId, hidden);
		Map<UUID, List<String>> tagsByDoc = tagsMapOf(visible);

		Set<String> tags = new LinkedHashSet<>();
		Map<UUID, DocumentTermRef> terms = new LinkedHashMap<>();
		Map<String, DocumentOwnerRef> owners = new LinkedHashMap<>();
		for (ClubDocument doc : visible) {
			tags.addAll(tagsByDoc.getOrDefault(doc.getId(), List.of()));
			if (doc.getTermId() != null && doc.getTermName() != null) {
				terms.putIfAbsent(doc.getTermId(), new DocumentTermRef(doc.getTermId(), doc.getTermName()));
			}
			String ownerKey = doc.getOwnerType().name() + ":" + (doc.getOwnerId() == null ? "CLUB" : doc.getOwnerId());
			owners.putIfAbsent(ownerKey, ownerRefOf(doc));
		}
		List<String> sortedTags = tags.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
		return new DocumentFacetsResponse(sortedTags, List.copyOf(terms.values()), List.copyOf(owners.values()));
	}

	@Transactional(readOnly = true)
	public DocumentDetailResponse get(UUID clubId, UUID documentId, UUID viewerId) {
		guard.requireRosterMember(clubId, viewerId);
		ClubDocument doc = documentRepository.findByIdAndClubId(documentId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.DOCUMENT_NOT_FOUND));
		requireCanView(doc, viewerId);
		return toDetail(doc, viewerId);
	}

	@Transactional
	public DocumentDetailResponse upload(
			UUID clubId,
			UUID actorId,
			MultipartFile file,
			String rawTitle,
			String rawDescription,
			String rawOwnerType,
			UUID ownerId,
			UUID termId,
			List<String> rawTags,
			String rawVisibility) {
		guard.requireRosterMember(clubId, actorId);
		DocumentOwnerType ownerType = parseOwnerType(rawOwnerType);
		if (ownerType == null) {
			if (listScopes(clubId, actorId).isEmpty()) {
				throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.document.forbidden.manage");
			}
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.document.validation")
				.withFieldError("ownerType", "Chọn nơi sở hữu hợp lệ.");
		}
		UUID normalizedOwnerId = ownerType == DocumentOwnerType.CLUB ? null : ownerId;
		if (!guard.can(Permission.DOC_01, clubId, ownerType, normalizedOwnerId, actorId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.document.forbidden.manage");
		}

		String title = rawTitle == null ? "" : rawTitle.strip();
		String description = rawDescription == null ? "" : rawDescription.strip();
		DocumentVisibility visibility = parseVisibility(rawVisibility);
		List<String> tags = normalizeTags(rawTags);

		Map<String, String> errors = new LinkedHashMap<>();
		if (title.length() < TITLE_MIN || title.length() > TITLE_MAX) {
			errors.put("title", "Tên tài liệu cần từ 3 đến 150 ký tự.");
		}
		if (description.length() > DESC_MAX) {
			errors.put("description", "Mô tả tối đa 1000 ký tự.");
		}
		if (visibility == null) {
			errors.put("visibility", "Chọn phạm vi xem hợp lệ.");
		}
		if (rawTags != null && tags.size() > TAGS_MAX) {
			errors.put("tags", "Tối đa 10 nhãn phân loại.");
		}
		if (tags.stream().anyMatch(t -> t.length() > TAG_LEN_MAX)) {
			errors.put("tags", "Mỗi nhãn tối đa 30 ký tự.");
		}

		String ownerName = "Toàn CLB";
		if (ownerType == DocumentOwnerType.DEPARTMENT) {
			Optional<DepartmentView> department = guard.activeDepartment(clubId, normalizedOwnerId);
			if (department.isEmpty()) {
				errors.put("ownerId", "Ban không tồn tại hoặc đã đóng.");
			}
			ownerName = department.map(DepartmentView::name).orElse(ownerName);
		}
		if (ownerType == DocumentOwnerType.EVENT) {
			EventScopeInfo eventScope = normalizedOwnerId == null
				? null
				: eventScopeProvider.findScope(clubId, "EVENT", normalizedOwnerId).orElse(null);
			if (eventScope == null || eventScope.readOnly()
					|| "DRAFT".equals(eventScope.eventStatus())
					|| "PENDING_APPROVAL".equals(eventScope.eventStatus())) {
				errors.put("ownerId", "Sự kiện không tồn tại hoặc chưa hoạt động.");
			}
			else {
				ownerName = eventScope.eventName();
			}
		}

		TermView resolvedTerm = null;
		if (termId != null) {
			resolvedTerm = termApi.findById(clubId, termId).orElse(null);
			if (resolvedTerm == null) {
				errors.put("termId", "Nhiệm kỳ không thuộc CLB.");
			}
		}
		else {
			resolvedTerm = termApi.findCurrent(clubId).orElse(null);
		}

		if (file == null) {
			errors.put("file", "Chọn tệp tài liệu để tải lên.");
		}
		if (!errors.isEmpty()) {
			BusinessException ex = new BusinessException(ErrorCode.VALIDATION).withDetail("error.document.validation");
			errors.forEach(ex::withFieldError);
			throw ex;
		}

		ValidatedFile validated = validateAndReadFile(file);
		UUID resolvedTermId = resolvedTerm == null ? null : resolvedTerm.id();
		String resolvedTermName = resolvedTerm == null ? null : resolvedTerm.name();

		Instant now = Instant.now(clock);
		String uploaderName = guard.fullNameOf(actorId);
		UUID fileId = fileStorage.store(FileCategory.DOCUMENT, actorId, validated.contentType(), validated.bytes());

		ClubDocument saved = documentRepository.saveAndFlush(ClubDocument.create(
			clubId, title, description, ownerType, normalizedOwnerId, ownerName,
			resolvedTermId, resolvedTermName, visibility,
			actorId, uploaderName, fileId, validated.fileName(), validated.bytes().length,
			validated.contentType(), now, tags));

		for (String tag : tags) {
			tagRepository.save(DocumentTag.of(saved.getId(), tag));
		}
		versionRepository.save(DocumentVersion.of(
			saved.getId(), 1, fileId, validated.fileName(), validated.bytes().length,
			validated.contentType(), "Tải lên lần đầu", actorId, uploaderName, now));

		return toDetail(saved, actorId);
	}

	@Transactional
	public DocumentDetailResponse uploadVersion(
			UUID clubId,
			UUID documentId,
			UUID actorId,
			MultipartFile file,
			String rawNote,
			Long version) {
		guard.requireRosterMember(clubId, actorId);
		ClubDocument doc = documentRepository.findByIdAndClubIdForUpdate(documentId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.DOCUMENT_NOT_FOUND));
		if (doc.isHidden() && !guard.seesHidden(clubId, actorId)) {
			throw new BusinessException(ErrorCode.DOCUMENT_HIDDEN);
		}
		boolean canUpload = doc.isHidden()
			? guard.canManage(doc, actorId)
			: guard.canUploadVersion(doc, actorId);
		if (!canUpload) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.document.forbidden.version");
		}
		DocumentGuard.requireVersion(version, doc.getVersion());
		if (doc.isHidden()) {
			throw new BusinessException(ErrorCode.DOCUMENT_HIDDEN).withStatus(HttpStatus.UNPROCESSABLE_CONTENT);
		}

		String note = rawNote == null ? "" : rawNote.strip();
		Map<String, String> errors = new LinkedHashMap<>();
		if (note.length() < NOTE_MIN || note.length() > NOTE_MAX) {
			errors.put("note", "Ghi chú thay đổi cần từ 5 đến 500 ký tự.");
		}
		if (file == null) {
			errors.put("file", "Chọn tệp phiên bản mới.");
		}
		if (!errors.isEmpty()) {
			BusinessException ex = new BusinessException(ErrorCode.VALIDATION).withDetail("error.document.validation");
			errors.forEach(ex::withFieldError);
			throw ex;
		}

		ValidatedFile validated = validateAndReadFile(file);
		Instant now = Instant.now(clock);
		String uploaderName = guard.fullNameOf(actorId);
		UUID fileId = fileStorage.store(FileCategory.DOCUMENT, actorId, validated.contentType(), validated.bytes());
		List<String> tags = tagRepository.findByDocumentIdOrderByTagAsc(doc.getId()).stream()
			.map(DocumentTag::getTag)
			.toList();

		int nextVersion = doc.applyNewVersion(
			fileId, validated.fileName(), validated.bytes().length, validated.contentType(),
			actorId, uploaderName, now, tags);
		doc = documentRepository.saveAndFlush(doc);
		versionRepository.save(DocumentVersion.of(
			doc.getId(), nextVersion, fileId, validated.fileName(), validated.bytes().length,
			validated.contentType(), note, actorId, uploaderName, now));

		return toDetail(doc, actorId);
	}

	@Transactional(readOnly = true)
	public DownloadedDocumentFile downloadCurrent(UUID clubId, UUID documentId, UUID viewerId) {
		guard.requireRosterMember(clubId, viewerId);
		ClubDocument doc = documentRepository.findByIdAndClubId(documentId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.DOCUMENT_NOT_FOUND));
		requireCanView(doc, viewerId);
		StoredFileContent content = fileStorage.load(FileCategory.DOCUMENT, doc.getFileId());
		return new DownloadedDocumentFile(doc.getFileName(), content.contentType(), content.content());
	}

	@Transactional(readOnly = true)
	public DownloadedDocumentFile downloadVersion(UUID clubId, UUID documentId, int versionNumber, UUID viewerId) {
		guard.requireRosterMember(clubId, viewerId);
		ClubDocument doc = documentRepository.findByIdAndClubId(documentId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.DOCUMENT_NOT_FOUND));
		requireCanView(doc, viewerId);
		DocumentVersion ver = versionRepository.findByDocumentIdAndVersionNumber(documentId, versionNumber)
			.orElseThrow(() -> new BusinessException(ErrorCode.VERSION_NOT_FOUND));
		StoredFileContent content = fileStorage.load(FileCategory.DOCUMENT, ver.getFileId());
		return new DownloadedDocumentFile(ver.getFileName(), content.contentType(), content.content());
	}

	@Transactional
	public DocumentDetailResponse hide(UUID clubId, UUID documentId, UUID actorId, HideDocumentRequest request) {
		guard.requireRosterMember(clubId, actorId);
		ClubDocument doc = documentRepository.findByIdAndClubIdForUpdate(documentId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.DOCUMENT_NOT_FOUND));
		if (doc.isHidden() && !guard.seesHidden(clubId, actorId)) {
			throw new BusinessException(ErrorCode.DOCUMENT_HIDDEN);
		}
		if (!guard.canViewDocument(doc, actorId)) {
			throw new BusinessException(ErrorCode.DOCUMENT_NOT_FOUND);
		}
		if (!guard.canHide(doc, actorId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.document.forbidden.manage");
		}
		DocumentGuard.requireVersion(request == null ? null : request.version(), doc.getVersion());
		if (doc.isHidden()) {
			throw new BusinessException(ErrorCode.DOCUMENT_HIDDEN).withStatus(HttpStatus.UNPROCESSABLE_CONTENT);
		}
		String reason = request == null ? "" : request.reason();
		if (reason.length() < NOTE_MIN || reason.length() > NOTE_MAX) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.document.validation")
				.withFieldError("reason", "Nhập lý do ẩn từ 5 đến 500 ký tự.");
		}
		doc.hide(actorId, guard.fullNameOf(actorId), reason, Instant.now(clock));
		doc = documentRepository.saveAndFlush(doc);
		return toDetail(doc, actorId);
	}

	@Transactional
	public DocumentDetailResponse restore(UUID clubId, UUID documentId, UUID actorId, RestoreDocumentRequest request) {
		guard.requireRosterMember(clubId, actorId);
		ClubDocument doc = documentRepository.findByIdAndClubIdForUpdate(documentId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.DOCUMENT_NOT_FOUND));
		if (!guard.seesHidden(clubId, actorId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.document.forbidden.hidden");
		}
		DocumentGuard.requireVersion(request == null ? null : request.version(), doc.getVersion());
		if (!doc.isHidden()) {
			throw new BusinessException(ErrorCode.DOCUMENT_NOT_HIDDEN);
		}
		doc.restore();
		doc = documentRepository.saveAndFlush(doc);
		return toDetail(doc, actorId);
	}

	private void requireCanView(ClubDocument doc, UUID viewerId) {
		if (doc.isHidden()) {
			if (!guard.seesHidden(doc.getClubId(), viewerId)) {
				throw new BusinessException(ErrorCode.DOCUMENT_HIDDEN);
			}
			return;
		}
		if (!guard.canViewDocument(doc, viewerId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.document.forbidden.view");
		}
	}

	private List<ClubDocument> visibleDocuments(UUID clubId, UUID viewerId, boolean hidden) {
		return documentRepository.findByClubIdOrderByUploadedAtDescIdDesc(clubId).stream()
			.filter(doc -> doc.isHidden() == hidden)
			.filter(doc -> guard.canViewDocument(doc, viewerId))
			.toList();
	}

	private Map<UUID, List<String>> tagsMapOf(List<ClubDocument> docs) {
		if (docs.isEmpty()) {
			return Map.of();
		}
		List<UUID> ids = docs.stream().map(ClubDocument::getId).toList();
		Map<UUID, List<String>> map = new HashMap<>();
		for (DocumentTag tag : tagRepository.findByDocumentIdInOrderByTagAsc(ids)) {
			map.computeIfAbsent(tag.getDocumentId(), k -> new ArrayList<>()).add(tag.getTag());
		}
		return map;
	}

	private DocumentSummaryResponse toSummary(ClubDocument doc, List<String> tags, UUID viewerId) {
		DocumentOwnerRef owner = ownerRefOf(doc);
		DocumentTermRef term = doc.getTermId() == null ? null : new DocumentTermRef(doc.getTermId(), doc.getTermName());
		DocumentPersonRef uploader = new DocumentPersonRef(doc.getUploadedBy(), doc.getUploadedByName());
		DocumentHiddenInfo hiddenInfo = doc.isHidden()
			? new DocumentHiddenInfo(
				new DocumentPersonRef(doc.getHiddenBy(), doc.getHiddenByName()),
				doc.getHiddenAt(),
				doc.getHiddenReason())
			: null;
		List<String> actions = new ArrayList<>();
		if (!doc.isHidden() && guard.canUploadVersion(doc, viewerId)) {
			actions.add("UPLOAD_VERSION");
		}
		if (!doc.isHidden() && guard.canHide(doc, viewerId)) {
			actions.add("HIDE");
		}
		if (doc.isHidden() && guard.seesHidden(doc.getClubId(), viewerId)) {
			actions.add("RESTORE");
		}
		return new DocumentSummaryResponse(
			doc.getId(), doc.getTitle(), doc.getFileName(), doc.getFileSize(), doc.getContentType(),
			owner, term, tags, doc.getVisibility().name(), uploader, doc.getUploadedAt(),
			doc.getCurrentVersion(), List.copyOf(actions), hiddenInfo, doc.getVersion());
	}

	private DocumentDetailResponse toDetail(ClubDocument doc, UUID viewerId) {
		List<String> tags = tagRepository.findByDocumentIdOrderByTagAsc(doc.getId()).stream()
			.map(DocumentTag::getTag)
			.toList();
		DocumentSummaryResponse s = toSummary(doc, tags, viewerId);
		List<DocumentVersionResponse> versions = versionRepository
			.findByDocumentIdOrderByVersionNumberDesc(doc.getId()).stream()
			.sorted(Comparator.comparingInt(DocumentVersion::getVersionNumber).reversed())
			.map(v -> new DocumentVersionResponse(
				v.getVersionNumber(), v.getFileName(), v.getFileSize(), v.getContentType(),
				v.getNote(), new DocumentPersonRef(v.getUploadedBy(), v.getUploadedByName()),
				v.getUploadedAt(), v.getVersionNumber() == doc.getCurrentVersion()))
			.toList();
		return new DocumentDetailResponse(
			s.id(), s.title(), s.fileName(), s.fileSize(), s.contentType(),
			s.owner(), s.term(), s.tags(), s.visibility(), s.uploadedBy(), s.uploadedAt(),
			s.currentVersion(), s.allowedActions(), s.hidden(), s.version(),
			doc.getDescription(), versions);
	}

	private static ValidatedFile validateAndReadFile(MultipartFile file) {
		if (file.isEmpty()) {
			throw new BusinessException(ErrorCode.INVALID_FILE).withDetail("error.document.file.empty");
		}
		if (file.getSize() > MAX_FILE_BYTES) {
			throw new BusinessException(ErrorCode.INVALID_FILE).withDetail("error.document.file.tooLarge");
		}
		String fileName = sanitizeFileName(file.getOriginalFilename());
		String ext = extensionOf(fileName);
		String canonicalContentType = ALLOWED_EXTENSIONS.get(ext);
		if (canonicalContentType == null) {
			throw new BusinessException(ErrorCode.INVALID_FILE).withDetail("error.document.file.type");
		}
		byte[] bytes;
		try {
			bytes = file.getBytes();
		}
		catch (IOException ex) {
			throw new BusinessException(ErrorCode.INVALID_FILE).withDetail("error.document.file.empty");
		}
		if (bytes.length == 0) {
			throw new BusinessException(ErrorCode.INVALID_FILE).withDetail("error.document.file.empty");
		}
		if (bytes.length > MAX_FILE_BYTES) {
			throw new BusinessException(ErrorCode.INVALID_FILE).withDetail("error.document.file.tooLarge");
		}
		if (!matchesMagicBytes(ext, bytes)) {
			throw new BusinessException(ErrorCode.INVALID_FILE).withDetail("error.document.file.type");
		}
		return new ValidatedFile(fileName, canonicalContentType, bytes);
	}

	private static boolean matchesMagicBytes(String ext, byte[] bytes) {
		return switch (ext) {
			case ".png" -> startsWith(bytes, PNG_SIG);
			case ".jpg", ".jpeg" -> startsWith(bytes, JPEG_SIG);
			case ".pdf" -> startsWith(bytes, PDF_SIG);
			case ".docx", ".xlsx", ".pptx" -> startsWith(bytes, ZIP_SIG);
			default -> false;
		};
	}

	private static boolean startsWith(byte[] data, byte[] prefix) {
		if (data.length < prefix.length) {
			return false;
		}
		for (int i = 0; i < prefix.length; i++) {
			if (data[i] != prefix[i]) {
				return false;
			}
		}
		return true;
	}

	private static String sanitizeFileName(String raw) {
		if (raw == null || raw.isBlank()) {
			return "tai-lieu";
		}
		String clean = raw.replace('\\', '/');
		int slash = clean.lastIndexOf('/');
		if (slash >= 0) {
			clean = clean.substring(slash + 1);
		}
		clean = clean.strip();
		return clean.length() > 255 ? clean.substring(clean.length() - 255) : clean;
	}

	private static String extensionOf(String fileName) {
		int dot = fileName.lastIndexOf('.');
		if (dot < 0 || dot == fileName.length() - 1) {
			return "";
		}
		return fileName.substring(dot).toLowerCase(Locale.ROOT);
	}

	private static List<String> normalizeTags(List<String> rawTags) {
		if (rawTags == null || rawTags.isEmpty()) {
			return List.of();
		}
		Set<String> seen = new LinkedHashSet<>();
		List<String> result = new ArrayList<>();
		for (String raw : rawTags) {
			if (raw == null) {
				continue;
			}
			String trimmed = raw.strip();
			if (trimmed.isEmpty()) {
				continue;
			}
			String key = trimmed.toLowerCase(Locale.ROOT);
			if (seen.add(key)) {
				result.add(trimmed);
			}
		}
		return List.copyOf(result);
	}

	private static DocumentOwnerType parseOwnerType(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		try {
			return DocumentOwnerType.valueOf(raw.strip());
		}
		catch (IllegalArgumentException ex) {
			return null;
		}
	}

	private static DocumentVisibility parseVisibility(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		try {
			return DocumentVisibility.valueOf(raw.strip());
		}
		catch (IllegalArgumentException ex) {
			return null;
		}
	}

	private record ValidatedFile(String fileName, String contentType, byte[] bytes) {

	}

}
