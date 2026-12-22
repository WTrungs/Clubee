package com.clubee.server.modules.club.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.file.api.FileStorage;
import com.clubee.server.modules.file.api.StoredFileContent;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component
@RequiredArgsConstructor
class ClubImageFiles {

	static final long MAX_BYTES = 15L * 1024 * 1024;

	private static final String PNG = "image/png";

	private static final String JPEG = "image/jpeg";

	private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

	private static final byte[] JPEG_SIGNATURE = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};

	private final FileStorage fileStorage;

	UUID store(ClubImageKind kind, UUID ownerId, MultipartFile file) {
		if (file == null) {
			throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.club.image.missing");
		}
		String contentType = contentTypeOf(file);
		String declared = file.getContentType();
		if (contentType == null || (declared != null && !declared.isEmpty() && !declared.equals(contentType))) {
			throw invalid(kind.wrongTypeKey());
		}
		if (file.isEmpty()) {
			throw invalid("error.club.image.empty");
		}
		if (file.getSize() > MAX_BYTES) {
			throw invalid("error.club.image.tooLarge");
		}
		byte[] content = read(file);
		if (!startsWith(content, contentType.equals(PNG) ? PNG_SIGNATURE : JPEG_SIGNATURE)) {
			throw invalid(kind.wrongTypeKey());
		}
		return fileStorage.store(kind.category(), ownerId, contentType, content);
	}

	StoredFileContent load(ClubImageKind kind, UUID fileId) {
		if (fileId == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND);
		}
		return fileStorage.load(kind.category(), fileId);
	}

	private static String contentTypeOf(MultipartFile file) {
		String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
		if (name.endsWith(".png")) {
			return PNG;
		}
		return name.endsWith(".jpg") || name.endsWith(".jpeg") ? JPEG : null;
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

}
