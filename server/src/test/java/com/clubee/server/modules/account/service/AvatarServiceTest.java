package com.clubee.server.modules.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.file.api.FileCategory;
import com.clubee.server.modules.file.api.FileStorage;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class AvatarServiceTest {

	private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0};

	private final UUID accountId = UUID.randomUUID();

	@Mock
	private AccountService accountService;

	@Mock
	private AccountRepository accountRepository;

	@Mock
	private FileStorage fileStorage;

	@Mock
	private ProfileService profileService;

	@InjectMocks
	private AvatarService service;

	@Test
	void uploadStoresImageAndPointsAccountToIt() {
		Account account = Account.register("an@example.com", "Nguyễn An", "hash");
		UUID fileId = UUID.randomUUID();
		when(accountService.getCurrent(accountId)).thenReturn(account);
		when(fileStorage.store(FileCategory.AVATAR, accountId, "image/png", PNG)).thenReturn(fileId);

		service.upload(accountId, new MockMultipartFile("file", "Anh.PNG", "image/png", PNG));

		assertThat(account.getAvatarUrl()).isEqualTo("/api/v1/files/avatars/" + fileId);
		assertThat(account.getProfileVersion()).isEqualTo(1);
		verify(accountRepository).saveAndFlush(account);
	}

	@Test
	void uploadRejectsMissingFile() {
		assertThatThrownBy(() -> service.upload(accountId, null))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.VALIDATION));
		verifyNoInteractions(fileStorage);
	}

	@Test
	void uploadRejectsOtherExtension() {
		assertInvalid(new MockMultipartFile("file", "a.gif", "image/gif", PNG));
	}

	@Test
	void uploadRejectsTypeThatDoesNotMatchExtension() {
		assertInvalid(new MockMultipartFile("file", "a.jpg", "image/png", PNG));
	}

	@Test
	void uploadRejectsContentThatIsNotAnImage() {
		assertInvalid(new MockMultipartFile("file", "a.png", "image/png", "<html>".getBytes()));
	}

	@Test
	void uploadRejectsEmptyFile() {
		assertInvalid(new MockMultipartFile("file", "a.png", "image/png", new byte[0]));
	}

	private void assertInvalid(MockMultipartFile file) {
		assertThatThrownBy(() -> service.upload(accountId, file))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.INVALID_FILE));
		verifyNoInteractions(fileStorage);
	}

}
