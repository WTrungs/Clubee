package com.clubee.server.modules.asset.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.modules.asset.dto.AssetIncidentPhotoResponse;
import com.clubee.server.modules.asset.dto.AssetIncidentResponse;
import com.clubee.server.modules.asset.dto.AssetPersonRef;
import com.clubee.server.modules.asset.dto.AssetRefResponse;
import com.clubee.server.modules.asset.dto.CreateIncidentRequest;
import com.clubee.server.modules.asset.entity.Asset;
import com.clubee.server.modules.asset.entity.AssetHistory;
import com.clubee.server.modules.asset.entity.AssetHistoryKind;
import com.clubee.server.modules.asset.entity.AssetIncident;
import com.clubee.server.modules.asset.entity.AssetIncidentPhoto;
import com.clubee.server.modules.asset.entity.AssetLoan;
import com.clubee.server.modules.asset.entity.IncidentKind;
import com.clubee.server.modules.asset.entity.IncidentResolution;
import com.clubee.server.modules.asset.repository.AssetHistoryRepository;
import com.clubee.server.modules.asset.repository.AssetIncidentPhotoRepository;
import com.clubee.server.modules.asset.repository.AssetIncidentRepository;
import com.clubee.server.modules.asset.repository.AssetLoanRepository;
import com.clubee.server.modules.asset.repository.AssetRepository;
import com.clubee.server.modules.file.api.FileCategory;
import com.clubee.server.modules.file.api.FileStorage;
import com.clubee.server.modules.file.api.StoredFileContent;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class AssetIncidentService {

	private static final int QUANTITY_MAX = 9_999;

	private static final int REASON_MIN = 5;

	private static final int REASON_MAX = 500;

	private static final int PHOTOS_MAX = 3;

	private static final long MAX_PHOTO_BYTES = 15L * 1024 * 1024;

	private static final byte[] JPEG_SIGNATURE = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};

	private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

	private final AssetRepository assetRepository;

	private final AssetLoanRepository loanRepository;

	private final AssetHistoryRepository historyRepository;

	private final AssetIncidentRepository incidentRepository;

	private final AssetIncidentPhotoRepository photoRepository;

	private final FileStorage fileStorage;

	private final AssetGuard guard;

	private final Clock clock;

	@Transactional
	public AssetIncidentPhotoResponse uploadPhoto(UUID clubId, UUID accountId, MultipartFile file) {
		guard.requireRosterMember(clubId, accountId);
		guard.requireAssetManager(clubId, accountId);
		if (file == null) {
			throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.asset.incident.photo.missing");
		}
		String contentType = contentTypeOf(file);
		byte[] content = readBytes(file);
		if (!startsWith(content, contentType.equals("image/png") ? PNG_SIGNATURE : JPEG_SIGNATURE)) {
			throw invalidPhoto("error.asset.incident.photo.type");
		}
		String fileName = sanitizeFileName(file.getOriginalFilename(), contentType);
		UUID fileId = fileStorage.store(FileCategory.ASSET_INCIDENT_PHOTO, accountId, contentType, content);
		AssetIncidentPhoto saved = photoRepository.save(AssetIncidentPhoto.upload(clubId, fileId, fileName, accountId));
		return new AssetIncidentPhotoResponse(saved.getId(), saved.getFileName());
	}

	@Transactional(readOnly = true)
	public StoredFileContent downloadPhoto(UUID clubId, UUID photoId, UUID accountId) {
		guard.requireRosterMember(clubId, accountId);
		guard.requireAssetManager(clubId, accountId);
		AssetIncidentPhoto photo = photoRepository.findByIdAndClubId(photoId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
		return fileStorage.load(FileCategory.ASSET_INCIDENT_PHOTO, photo.getFileId());
	}

	@Transactional
	public AssetIncidentResponse create(UUID clubId, UUID assetId, UUID accountId, CreateIncidentRequest request) {
		guard.requireRosterMember(clubId, accountId);
		Asset asset = assetRepository.findByIdAndClubIdForUpdate(assetId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.ASSET_NOT_FOUND));
		guard.requireAssetManager(clubId, accountId);

		Map<String, String> errors = new LinkedHashMap<>();
		IncidentKind kind = parseKind(request.kind());
		if (kind == null) {
			errors.put("kind", "validation.asset.incident.kind.required");
		}
		Integer quantity = request.quantity();
		if (quantity == null || quantity < 1 || quantity > QUANTITY_MAX) {
			errors.put("quantity", "validation.asset.incident.quantity.min");
		}
		if (request.description().length() < REASON_MIN || request.description().length() > REASON_MAX) {
			errors.put("description", "validation.asset.incident.description.size");
		}
		IncidentResolution resolution = validateIncidentExtras(
			clubId, accountId, request.resolution(), request.resolutionNote(), request.photoIds(), "", errors);

		int available = Math.max(0, asset.getGoodQty() - loanRepository.sumOnLoanByAssetId(asset.getId()));
		if (!errors.containsKey("quantity") && quantity > available) {
			if (available == 0) {
				throw new BusinessException(ErrorCode.NOT_ENOUGH_AVAILABLE).withDetail("error.asset.notEnoughIncidentZero");
			}
			throw new BusinessException(ErrorCode.NOT_ENOUGH_AVAILABLE, available)
				.withDetail("error.asset.notEnoughIncident");
		}
		if (!errors.isEmpty()) {
			BusinessException ex = new BusinessException(ErrorCode.VALIDATION).withDetail("error.asset.incident.validation");
			errors.forEach(ex::withFieldError);
			throw ex;
		}

		Instant now = Instant.now(clock);
		int damagedDelta = kind == IncidentKind.DAMAGED ? quantity : 0;
		int lostDelta = kind == IncidentKind.LOST ? quantity : 0;
		asset.recordDamageOrLoss(damagedDelta, lostDelta);
		assetRepository.save(asset);

		String actorName = guard.fullNameOf(accountId);
		String resolutionNote = request.resolutionNote() == null || request.resolutionNote().isEmpty()
			? null
			: request.resolutionNote();
		List<String> attachedPhotoUrls = new ArrayList<>();
		AssetIncident saved = recordIncident(
			asset, null, kind, quantity, request.description(), resolution, resolutionNote,
			request.photoIds(), attachedPhotoUrls, accountId, actorName, now);
		return toResponse(saved, attachedPhotoUrls);
	}

	@Transactional(readOnly = true)
	public PageResponse<AssetIncidentResponse> list(
			UUID clubId, UUID accountId, UUID assetId, int page, int size) {
		guard.requireRosterMember(clubId, accountId);
		guard.requireAssetManager(clubId, accountId);
		int safePage = Math.max(0, page);
		int safeSize = Math.clamp(size, 1, 100);
		Page<AssetIncident> result = incidentRepository.findByClub(clubId, assetId, PageRequest.of(safePage, safeSize));
		List<UUID> incidentIds = result.getContent().stream().map(AssetIncident::getId).toList();
		Map<UUID, List<String>> photosByIncident = new HashMap<>();
		if (!incidentIds.isEmpty()) {
			for (AssetIncidentPhoto photo : photoRepository.findByIncidentIdInOrderByCreatedAtAscIdAsc(incidentIds)) {
				photosByIncident.computeIfAbsent(photo.getIncidentId(), k -> new ArrayList<>())
					.add(photoUrl(clubId, photo.getId()));
			}
		}
		return PageResponse.from(result.map(
			incident -> toResponse(incident, photosByIncident.getOrDefault(incident.getId(), List.of()))));
	}

	IncidentResolution validateIncidentExtras(
			UUID clubId,
			UUID accountId,
			String resolutionRaw,
			String resolutionNote,
			List<UUID> photoIds,
			String fieldPrefix,
			Map<String, String> errors) {
		IncidentResolution resolution = parseResolution(resolutionRaw);
		if (resolution == null) {
			errors.put(fieldPrefix + "resolution", "validation.asset.incident.resolution.required");
		}
		if (resolutionNote != null && resolutionNote.length() > REASON_MAX) {
			errors.put(fieldPrefix + "resolutionNote", "validation.asset.incident.resolutionNote.size");
		}
		if (photoIds != null && !photoIds.isEmpty()) {
			Set<UUID> uniqueIds = new LinkedHashSet<>(photoIds);
			if (uniqueIds.size() > PHOTOS_MAX || uniqueIds.size() != photoIds.size() || uniqueIds.contains(null)) {
				errors.put(fieldPrefix + "photoIds", "validation.asset.incident.photos.invalid");
			}
			else {
				List<AssetIncidentPhoto> found = photoRepository
					.findByIdInAndClubIdAndUploadedByAndIncidentIdIsNull(uniqueIds, clubId, accountId);
				if (found.size() != uniqueIds.size()) {
					errors.put(fieldPrefix + "photoIds", "validation.asset.incident.photos.invalid");
				}
			}
		}
		return resolution;
	}

	AssetIncident recordIncident(
			Asset asset,
			AssetLoan loan,
			IncidentKind kind,
			int quantity,
			String description,
			IncidentResolution resolution,
			String resolutionNote,
			List<UUID> photoIds,
			List<String> attachedPhotoUrls,
			UUID actorId,
			String actorName,
			Instant at) {
		AssetIncident incident = incidentRepository.save(AssetIncident.record(
			asset.getClubId(),
			asset.getId(),
			asset.getName(),
			loan == null ? null : loan.getId(),
			loan == null ? null : loan.getBorrowerId(),
			loan == null ? null : loan.getBorrowerName(),
			kind,
			quantity,
			description,
			resolution,
			resolutionNote,
			actorId,
			actorName,
			at));
		if (photoIds != null && !photoIds.isEmpty()) {
			Set<UUID> uniqueIds = new LinkedHashSet<>(photoIds);
			List<AssetIncidentPhoto> photos = photoRepository
				.findByIdInAndClubIdAndUploadedByAndIncidentIdIsNull(uniqueIds, asset.getClubId(), actorId);
			if (photos.size() != uniqueIds.size()) {
				throw new BusinessException(ErrorCode.VALIDATION)
					.withDetail("error.asset.incident.validation")
					.withFieldError("photoIds", "validation.asset.incident.photos.invalid");
			}
			for (AssetIncidentPhoto photo : photos) {
				photo.attachTo(incident.getId());
				photoRepository.save(photo);
				if (attachedPhotoUrls != null) {
					attachedPhotoUrls.add(photoUrl(asset.getClubId(), photo.getId()));
				}
			}
		}
		String whose = loan == null ? "" : " khi " + loan.getBorrowerName() + " mượn";
		String kindLabel = kind == IncidentKind.DAMAGED ? "Hỏng" : "Mất";
		String summary = kindLabel + " " + quantity + " chiếc" + whose + ". Hướng xử lý: " + resolution.label();
		historyRepository.save(AssetHistory.record(
			asset.getId(), asset.getClubId(), actorId, actorName,
			AssetHistoryKind.INCIDENT, summary, description, at));
		return incident;
	}

	private static String photoUrl(UUID clubId, UUID photoId) {
		return "/api/v1/clubs/" + clubId + "/asset-incident-photos/" + photoId;
	}

	private static AssetIncidentResponse toResponse(AssetIncident incident, List<String> photoUrls) {
		AssetPersonRef borrower = incident.getBorrowerId() == null
			? null
			: new AssetPersonRef(incident.getBorrowerId(), incident.getBorrowerName());
		return new AssetIncidentResponse(
			incident.getId(),
			new AssetRefResponse(incident.getAssetId(), incident.getAssetName()),
			incident.getLoanId(),
			borrower,
			incident.getKind().name(),
			incident.getQuantity(),
			incident.getDescription(),
			List.copyOf(photoUrls),
			incident.getResolution().name(),
			incident.getResolutionNote(),
			new AssetPersonRef(incident.getReportedBy(), incident.getReportedByName()),
			incident.getReportedAt());
	}

	private static String contentTypeOf(MultipartFile file) {
		String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
		String expected = null;
		if (name.endsWith(".png")) {
			expected = "image/png";
		}
		else if (name.endsWith(".jpg") || name.endsWith(".jpeg")) {
			expected = "image/jpeg";
		}
		String declared = file.getContentType();
		if (expected == null || (declared != null && !declared.isEmpty() && !declared.equals(expected))) {
			throw invalidPhoto("error.asset.incident.photo.type");
		}
		if (file.isEmpty()) {
			throw invalidPhoto("error.asset.incident.photo.empty");
		}
		if (file.getSize() > MAX_PHOTO_BYTES) {
			throw invalidPhoto("error.asset.incident.photo.tooLarge");
		}
		return expected;
	}

	private static String sanitizeFileName(String originalFilename, String contentType) {
		if (originalFilename == null || originalFilename.isBlank()) {
			return contentType.equals("image/png") ? "incident.png" : "incident.jpg";
		}
		String stripped = originalFilename.replace("\\", "/");
		int slash = stripped.lastIndexOf('/');
		String base = slash >= 0 ? stripped.substring(slash + 1) : stripped;
		return base.length() > 255 ? base.substring(0, 255) : base;
	}

	private static byte[] readBytes(MultipartFile file) {
		try {
			return file.getBytes();
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	private static boolean startsWith(byte[] content, byte[] signature) {
		return content.length >= signature.length
			&& Arrays.equals(content, 0, signature.length, signature, 0, signature.length);
	}

	private static BusinessException invalidPhoto(String detailKey) {
		return new BusinessException(ErrorCode.INVALID_FILE).withDetail(detailKey);
	}

	private static IncidentKind parseKind(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		try {
			return IncidentKind.valueOf(raw.strip());
		}
		catch (IllegalArgumentException ex) {
			return null;
		}
	}

	private static IncidentResolution parseResolution(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		try {
			return IncidentResolution.valueOf(raw.strip());
		}
		catch (IllegalArgumentException ex) {
			return null;
		}
	}

}
