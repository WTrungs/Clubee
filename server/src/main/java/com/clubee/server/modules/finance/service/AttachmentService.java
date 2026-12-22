package com.clubee.server.modules.finance.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.file.api.FileCategory;
import com.clubee.server.modules.file.api.FileStorage;
import com.clubee.server.modules.finance.dto.FileRefResponse;
import com.clubee.server.modules.finance.entity.AdvanceStatus;
import com.clubee.server.modules.finance.entity.FinanceAttachment;
import com.clubee.server.modules.finance.repository.AdvanceRepository;
import com.clubee.server.modules.finance.repository.FinanceAttachmentRepository;
import com.clubee.server.modules.org.api.Permission;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class AttachmentService {

	static final long MAX_BYTES = 15L * 1024 * 1024;

	private static final int NAME_MAX = 255;

	private static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

	private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

	private static final String PPTX = "application/vnd.openxmlformats-officedocument.presentationml.presentation";

	private static final Map<String, String> TYPES = Map.of("jpg", "image/jpeg", "jpeg", "image/jpeg", "png",
		"image/png", "pdf", "application/pdf", "docx", DOCX, "xlsx", XLSX, "pptx", PPTX);

	private static final Map<String, byte[]> SIGNATURES = Map.of("image/jpeg", new byte[] {(byte) 0xFF, (byte) 0xD8,
		(byte) 0xFF}, "image/png", new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'},
		"application/pdf", new byte[] {'%', 'P', 'D', 'F'}, DOCX, zip(), XLSX, zip(), PPTX, zip());

	private static final Set<Permission> LEDGER_UPLOADS = Set.of(Permission.FIN_02, Permission.FIN_03,
		Permission.FIN_05);

	private final FinanceGate gate;

	private final FileStorage fileStorage;

	private final FinanceAttachmentRepository attachmentRepository;

	private final AdvanceRepository advanceRepository;

	@Transactional
	public FileRefResponse upload(UUID clubId, UUID accountId, MultipartFile file) {
		FinanceViewer viewer = gate.enterForWrite(clubId, accountId);
		if (!canUpload(viewer)) {
			FinanceGate.forbid("error.finance.forbidden.upload");
		}
		if (file == null) {
			throw new BusinessException(ErrorCode.VALIDATION).withFieldError("file", "validation.finance.file.missing");
		}
		String name = nameOf(file);
		String extension = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT)
			: "";
		String contentType = TYPES.get(extension);
		String declared = file.getContentType();
		if (contentType == null || (declared != null && !declared.isBlank() && !declared.equals(contentType))) {
			throw invalid("error.finance.file.type");
		}
		if (file.isEmpty()) {
			throw invalid("error.finance.file.empty");
		}
		if (file.getSize() > MAX_BYTES) {
			throw invalid("error.finance.file.tooLarge");
		}
		byte[] content = read(file);
		if (!startsWith(content, SIGNATURES.get(contentType))) {
			throw invalid("error.finance.file.type");
		}
		UUID fileId = fileStorage.store(FileCategory.FINANCE_ATTACHMENT, accountId, contentType, name, content);
		attachmentRepository.saveAndFlush(FinanceAttachment.uploaded(fileId, clubId, accountId));
		return fileStorage.describe(List.of(fileId)).stream()
			.findFirst()
			.map(stored -> FinanceViews.fileRef(fileId, stored))
			.orElseThrow();
	}

	private boolean canUpload(FinanceViewer viewer) {
		if (!viewer.member()) {
			return false;
		}
		if (LEDGER_UPLOADS.stream().anyMatch(viewer::has) || !viewer.events().ledEventIds().isEmpty()) {
			return true;
		}
		Set<Permission> anywhere = gate.permissionsAnywhere(viewer.clubId(), viewer.accountId());
		return anywhere.contains(Permission.FIN_01) || anywhere.contains(Permission.FIN_07)
			|| advanceRepository.existsByClubIdAndRequesterIdAndStatusIn(viewer.clubId(), viewer.accountId(),
				AdvanceStatus.HELD);
	}

	private static String nameOf(MultipartFile file) {
		String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
		String base = original.substring(Math.max(original.lastIndexOf('/'), original.lastIndexOf('\\')) + 1).strip();
		if (base.length() > NAME_MAX) {
			base = base.substring(base.length() - NAME_MAX);
		}
		return base;
	}

	private static byte[] read(MultipartFile file) {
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

	private static BusinessException invalid(String detailKey) {
		return new BusinessException(ErrorCode.INVALID_FILE).withDetail(detailKey);
	}

	private static byte[] zip() {
		return new byte[] {'P', 'K', 3, 4};
	}

}
