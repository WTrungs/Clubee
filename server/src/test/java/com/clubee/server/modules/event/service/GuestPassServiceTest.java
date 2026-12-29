package com.clubee.server.modules.event.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.club.api.ClubActivitySettings;
import com.clubee.server.modules.club.api.ClubBrand;
import com.clubee.server.modules.club.api.ClubDirectoryQuery;
import com.clubee.server.modules.event.dto.GuestPassResponse;
import com.clubee.server.modules.event.dto.GuestRegistrationRequest;
import com.clubee.server.modules.event.dto.PublicEventDetailResponse;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventFormat;
import com.clubee.server.modules.event.entity.EventRegistration;
import com.clubee.server.modules.event.entity.EventRegistrationStatus;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.repository.EventRegistrationRepository;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.mail.api.MailOutbox;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class GuestPassServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-11-10T03:00:00Z");

	@Mock
	private EventRepository eventRepository;

	@Mock
	private EventRegistrationRepository registrationRepository;

	@Mock
	private EventRegistrationService registrationService;

	@Mock
	private EventGuard guard;

	@Mock
	private ClubDirectoryQuery clubDirectoryQuery;

	@Mock
	private MailOutbox mailOutbox;

	private GuestPassService guestPassService;

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(NOW, ZoneId.of("Asia/Ho_Chi_Minh"));
		lenient().when(guard.activitySettingsOf(CLUB_ID)).thenReturn(ClubActivitySettings.DEFAULTS);
		guestPassService = new GuestPassService(
			eventRepository, registrationRepository, registrationService, guard, clubDirectoryQuery, mailOutbox, clock);
	}

	@Test
	void publicEventCarriesShortNameAndLogoOfItsClub() {
		Event event = Event.create(
			CLUB_ID, "CLB Guitar", "Đêm nhạc mở", "Mở cho khách",
			NOW.plus(Duration.ofDays(3)), NOW.plus(Duration.ofDays(3)).plus(Duration.ofHours(2)),
			EventFormat.OFFLINE, "Hội trường B", null, null, null, true, false,
			EventStatus.REGISTRATION_OPEN, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
		UUID eventId = UUID.randomUUID();
		ReflectionTestUtils.setField(event, "id", eventId);
		when(eventRepository.findById(eventId)).thenReturn(Optional.of(event));
		when(registrationRepository.findActiveByEventId(eventId)).thenReturn(List.of());
		when(clubDirectoryQuery.findBrand(CLUB_ID)).thenReturn(Optional.of(new ClubBrand("GT", "/logo?v=1")));

		PublicEventDetailResponse response = guestPassService.getPublicEvent(eventId);

		assertThat(response.clubShortName()).isEqualTo("GT");
		assertThat(response.clubLogoUrl()).isEqualTo("/logo?v=1");
	}

	@Test
	void registerGuestEnqueuesEmailMasksContactAndCancelsWithWaitlistPromotion() {
		Event event = Event.create(
			CLUB_ID, "CLB Guitar", "Đêm nhạc mở", "Mở cho khách",
			NOW.plus(Duration.ofDays(3)), NOW.plus(Duration.ofDays(3)).plus(Duration.ofHours(2)),
			EventFormat.OFFLINE, "Hội trường B", null, 1, null, true, false,
			EventStatus.REGISTRATION_OPEN, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
		UUID eventId = UUID.randomUUID();
		ReflectionTestUtils.setField(event, "id", eventId);

		when(eventRepository.findByIdForUpdate(eventId)).thenReturn(Optional.of(event));
		when(registrationRepository.findActiveByEventId(eventId)).thenReturn(List.of());
		when(registrationRepository.save(any(EventRegistration.class))).thenAnswer(inv -> {
			EventRegistration r = inv.getArgument(0);
			if (r.getId() == null) {
				ReflectionTestUtils.setField(r, "id", UUID.randomUUID());
			}
			return r;
		});

		GuestPassResponse pass = guestPassService.registerGuest(
			eventId, new GuestRegistrationRequest("Trần Khách", "khach@example.com", "0912345678"));
		assertThat(pass.status()).isEqualTo("CONFIRMED");
		assertThat(pass.code()).startsWith("GP-");
		assertThat(pass.emailHint()).isEqualTo("k***@example.com");
		assertThat(pass.phoneHint()).isEqualTo("091****678");
		verify(mailOutbox).enqueue(any());

		EventRegistration saved = EventRegistration.forGuest(
			eventId, CLUB_ID, "Trần Khách", "khach@example.com", "0912345678",
			pass.code(), EventRegistrationStatus.CONFIRMED, NOW);
		when(registrationRepository.findByGuestCode(pass.code())).thenReturn(Optional.of(saved));

		GuestPassResponse cancelled = guestPassService.cancelPass(pass.code());
		assertThat(cancelled.status()).isEqualTo("CANCELLED");
		verify(registrationService).promoteNextWaitlisted(event, NOW);

		assertThatThrownBy(() -> guestPassService.cancelPass(pass.code()))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.REGISTRATION_CANCELLED);
	}

	@Test
	void cancelPassBlockedWithin24hCutoff() {
		Event soonEvent = Event.create(
			CLUB_ID, "CLB Guitar", "Đêm nhạc sắp diễn ra", "Mở cho khách",
			NOW.plus(Duration.ofHours(12)), NOW.plus(Duration.ofHours(14)),
			EventFormat.OFFLINE, "Hội trường B", null, 10, null, true, false,
			EventStatus.REGISTRATION_OPEN, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
		UUID eventId = UUID.randomUUID();
		ReflectionTestUtils.setField(soonEvent, "id", eventId);
		EventRegistration reg = EventRegistration.forGuest(
			eventId, CLUB_ID, "Khách", "k@example.com", "0912345678",
			"GP-SOON01", EventRegistrationStatus.CONFIRMED, NOW.minus(Duration.ofDays(1)));
		when(registrationRepository.findByGuestCode("GP-SOON01")).thenReturn(Optional.of(reg));
		when(eventRepository.findByIdForUpdate(eventId)).thenReturn(Optional.of(soonEvent));

		assertThatThrownBy(() -> guestPassService.cancelPass("GP-SOON01"))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.REGISTRATION_LOCKED);
	}

}
