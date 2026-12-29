package com.clubee.server.modules.document.service;

import com.clubee.server.modules.document.api.DocumentProvisioning;
import com.clubee.server.modules.document.entity.ClubDocument;
import com.clubee.server.modules.document.entity.DocumentOwnerType;
import com.clubee.server.modules.document.entity.DocumentTag;
import com.clubee.server.modules.document.entity.DocumentVersion;
import com.clubee.server.modules.document.entity.DocumentVisibility;
import com.clubee.server.modules.document.repository.ClubDocumentRepository;
import com.clubee.server.modules.document.repository.DocumentTagRepository;
import com.clubee.server.modules.document.repository.DocumentVersionRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class DocumentProvisioningService implements DocumentProvisioning {

	private final ClubDocumentRepository documentRepository;

	private final DocumentTagRepository tagRepository;

	private final DocumentVersionRepository versionRepository;

	@Override
	@Transactional(readOnly = true)
	public boolean exists(UUID clubId, String title) {
		return documentRepository.findByClubIdOrderByUploadedAtDescIdDesc(clubId).stream()
			.anyMatch(d -> d.getTitle().equalsIgnoreCase(title));
	}

	@Override
	@Transactional
	public UUID createDocumentIfMissing(SeedDocument spec) {
		Optional<ClubDocument> existing = documentRepository.findByClubIdOrderByUploadedAtDescIdDesc(spec.clubId())
			.stream()
			.filter(d -> d.getTitle().equalsIgnoreCase(spec.title()))
			.findFirst();
		if (existing.isPresent()) {
			return existing.get().getId();
		}
		ClubDocument doc = documentRepository.saveAndFlush(ClubDocument.create(
			spec.clubId(),
			spec.title(),
			spec.description(),
			DocumentOwnerType.valueOf(spec.ownerType()),
			spec.ownerId(),
			spec.ownerName(),
			spec.termId(),
			spec.termName(),
			DocumentVisibility.valueOf(spec.visibility()),
			spec.createdBy(),
			spec.createdByName(),
			spec.fileId(),
			spec.fileName(),
			spec.fileSize(),
			spec.contentType(),
			spec.uploadedAt(),
			spec.tags()));
		for (String tag : spec.tags()) {
			tagRepository.save(DocumentTag.of(doc.getId(), tag));
		}
		versionRepository.save(DocumentVersion.of(doc.getId(), 1, spec.fileId(), spec.fileName(), spec.fileSize(),
			spec.contentType(), spec.v1Note(), spec.createdBy(), spec.createdByName(), spec.uploadedAt()));
		return doc.getId();
	}

	@Override
	@Transactional
	public void addVersion(UUID documentId, UUID clubId, UUID fileId, String fileName, long fileSize,
		String contentType, String note, UUID uploadedBy, String uploadedByName, Instant uploadedAt,
		List<String> tags) {
		ClubDocument doc = documentRepository.findByIdAndClubId(documentId, clubId)
			.orElseThrow(() -> new IllegalStateException("Missing document: " + documentId));
		int nextVersion = doc.applyNewVersion(fileId, fileName, fileSize, contentType, uploadedBy, uploadedByName,
			uploadedAt, tags);
		documentRepository.saveAndFlush(doc);
		versionRepository.save(DocumentVersion.of(documentId, nextVersion, fileId, fileName, fileSize, contentType,
			note, uploadedBy, uploadedByName, uploadedAt));
	}

}
