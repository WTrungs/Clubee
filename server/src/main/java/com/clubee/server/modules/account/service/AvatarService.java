package com.clubee.server.modules.account.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.dto.ProfileResponse;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.file.api.FileCategory;
import com.clubee.server.modules.file.api.FileStorage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class AvatarService {

	private static final long MAX_BYTES = 15L * 1024 * 1024;

	private static final String PATH_PREFIX = "/api/v1/files/avatars/";

	private static final byte[] JPEG_SIGNATURE = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};

	private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

	private final AccountService accountService;

	private final AccountRepository accountRepository;

	private final FileStorage fileStorage;

	private final ProfileService profileService;

	public ProfileResponse upload(UUID accountId, MultipartFile file) {
		accountService.getCurrent(accountId);
		if (file == null) {
			throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.account.avatar.missing");
		}
		String contentType = contentTypeOf(file);
		byte[] content = read(file);
		if (!startsWith(content, contentType.equals("image/png") ? PNG_SIGNATURE : JPEG_SIGNATURE)) {
			throw invalid("error.account.avatar.type");
		}
		UUID fileId = fileStorage.store(FileCategory.AVATAR, accountId, contentType, content);
		Account account = accountService.getCurrent(accountId);
		account.changeAvatar(PATH_PREFIX + fileId);
		accountRepository.saveAndFlush(account);
		return profileService.get(accountId);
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
			throw invalid("error.account.avatar.type");
		}
		if (file.isEmpty()) {
			throw invalid("error.account.avatar.empty");
		}
		if (file.getSize() > MAX_BYTES) {
			throw invalid("error.account.avatar.tooLarge");
		}
		return expected;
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
