package com.clubee.server.modules.club.service;

import static com.clubee.server.modules.club.service.ClubFixtures.ACCOUNT_ID;
import static com.clubee.server.modules.club.service.ClubFixtures.CLUB_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.entity.ClubStatus;
import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.file.api.FileCategory;
import com.clubee.server.modules.file.api.FileStorage;
import com.clubee.server.modules.file.api.StoredFileContent;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.Permission;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

@ExtendWith(MockitoExtension.class)
class ClubImageServiceTest {

	private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0};

	private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0};

	private static final UUID FILE_ID = UUID.randomUUID();

	@Mock
	private ClubRepository clubRepository;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private ClubAccess clubAccess;

	@Mock
	private FileStorage fileStorage;

	@Mock
	private ClubService clubService;

	private final Club club = ClubFixtures.club();

	private ClubImageService service;

	@BeforeEach
	void setUp() {
		service = new ClubImageService(clubRepository, new ClubGuard(clubRepository, membershipQuery), clubAccess,
			new ClubImageFiles(fileStorage), clubService);
		lenient().when(clubRepository.findById(CLUB_ID)).thenReturn(Optional.of(club));
		memberIs(MemberStatus.ACTIVE);
		editorIs(true);
	}

	@Test
	void changeLogoStoresFileAndPointsClubToIt() {
		when(fileStorage.store(FileCategory.CLUB_LOGO, ACCOUNT_ID, "image/png", PNG)).thenReturn(FILE_ID);

		service.changeLogo(CLUB_ID, ACCOUNT_ID, file("Logo.PNG", "image/png", PNG));

		assertThat(club.getLogoFileId()).isEqualTo(FILE_ID);
		assertThat(club.getCoverFileId()).isNull();
		verify(clubRepository).saveAndFlush(club);
		verify(clubService).get(CLUB_ID, ACCOUNT_ID);
	}

	@Test
	void changeCoverAcceptsJpegWithoutDeclaredType() {
		when(fileStorage.store(FileCategory.CLUB_COVER, ACCOUNT_ID, "image/jpeg", JPEG)).thenReturn(FILE_ID);

		service.changeCover(CLUB_ID, ACCOUNT_ID, file("bia.jpeg", null, JPEG));

		assertThat(club.getCoverFileId()).isEqualTo(FILE_ID);
		assertThat(club.getLogoFileId()).isNull();
	}

	@ParameterizedTest
	@EnumSource(value = ClubImageKind.class, names = {"LOGO", "COVER"})
	void changeChecksClubMembershipDissolvedPermissionThenFile(ClubImageKind kind) {
		assertCode(() -> change(kind, UUID.randomUUID()), ErrorCode.CLUB_NOT_FOUND);

		club.changeStatus(ClubStatus.DISSOLVED);
		editorIs(false);
		memberIs(MemberStatus.PENDING);
		assertCode(() -> change(kind, CLUB_ID), ErrorCode.NOT_A_MEMBER);

		memberIs(MemberStatus.ACTIVE);
		assertCode(() -> change(kind, CLUB_ID), ErrorCode.CLUB_DISSOLVED);

		club.changeStatus(ClubStatus.SUSPENDED);
		assertCode(() -> change(kind, CLUB_ID), ErrorCode.FORBIDDEN);

		editorIs(true);
		assertCode(() -> change(kind, CLUB_ID), ErrorCode.VALIDATION);
		verifyNoInteractions(fileStorage);
	}

	@Test
	void changeRejectsFilesThatAreNotSmallImages() {
		assertDetail(file("logo.gif", "image/gif", PNG), "error.club.image.logoType");
		assertDetail(file("logo.jpg", "image/png", PNG), "error.club.image.logoType");
		assertDetail(file("logo.png", "image/png", "<html>".getBytes()), "error.club.image.logoType");
		assertDetail(file("logo.png", "image/png", JPEG), "error.club.image.logoType");
		assertDetail(file(null, "image/png", PNG), "error.club.image.logoType");
		assertDetail(file("logo.png", "image/png", new byte[0]), "error.club.image.empty");
		assertDetail(file("logo.png", "image/png", new byte[(int) ClubImageFiles.MAX_BYTES + 1]),
			"error.club.image.tooLarge");
		assertThat(club.getLogoFileId()).isNull();
		verifyNoInteractions(fileStorage);
	}

	@Test
	void imagesOfActiveClubAreOpenToEveryone() {
		StoredFileContent image = new StoredFileContent("image/png", PNG);
		club.changeLogo(FILE_ID);
		when(fileStorage.load(FileCategory.CLUB_LOGO, FILE_ID)).thenReturn(image);

		assertThat(service.logo(CLUB_ID, null)).isSameAs(image);
		assertCode(() -> service.cover(CLUB_ID, null), ErrorCode.NOT_FOUND);
		assertCode(() -> service.logo(UUID.randomUUID(), null), ErrorCode.CLUB_NOT_FOUND);
	}

	@ParameterizedTest
	@EnumSource(value = ClubStatus.class, names = {"SUSPENDED", "DISSOLVED"})
	void imagesOfInactiveClubAreOnlyForItsMembers(ClubStatus status) {
		StoredFileContent image = new StoredFileContent("image/jpeg", JPEG);
		club.changeStatus(status);
		club.changeCover(FILE_ID);
		lenient().when(fileStorage.load(FileCategory.CLUB_COVER, FILE_ID)).thenReturn(image);

		assertCode(() -> service.cover(CLUB_ID, null), ErrorCode.CLUB_NOT_FOUND);
		for (MemberStatus outside : new MemberStatus[] {MemberStatus.PENDING, MemberStatus.LEFT}) {
			memberIs(outside);
			assertCode(() -> service.cover(CLUB_ID, ACCOUNT_ID), ErrorCode.CLUB_NOT_FOUND);
		}
		for (MemberStatus inside : MemberStatus.ROSTER) {
			memberIs(inside);
			assertThat(service.cover(CLUB_ID, ACCOUNT_ID)).isSameAs(image);
		}
	}

	private void change(ClubImageKind kind, UUID clubId) {
		if (kind == ClubImageKind.LOGO) {
			service.changeLogo(clubId, ACCOUNT_ID, null);
		} else {
			service.changeCover(clubId, ACCOUNT_ID, null);
		}
	}

	private void memberIs(MemberStatus status) {
		lenient().when(membershipQuery.findCurrent(CLUB_ID, ACCOUNT_ID))
			.thenReturn(Optional.of(ClubFixtures.membership(status)));
	}

	private void editorIs(boolean granted) {
		lenient().when(clubAccess.can(CLUB_ID, ACCOUNT_ID, Permission.CLB_01, AccessScope.club())).thenReturn(granted);
	}

	private void assertDetail(MultipartFile file, String detailKey) {
		assertThatThrownBy(() -> service.changeLogo(CLUB_ID, ACCOUNT_ID, file))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.INVALID_FILE);
				assertThat(error.getDetailKey()).isEqualTo(detailKey);
			});
	}

	private static MockMultipartFile file(String name, String contentType, byte[] content) {
		return new MockMultipartFile("file", name, contentType, content);
	}

	private static void assertCode(Runnable call, ErrorCode code) {
		assertThatThrownBy(call::run).isInstanceOfSatisfying(BusinessException.class,
			error -> assertThat(error.getErrorCode()).isEqualTo(code));
	}

}
