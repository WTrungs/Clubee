package com.clubee.server.modules.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.dto.ChannelPreferenceResponse;
import com.clubee.server.modules.notification.dto.NotificationPreferencesResponse;
import com.clubee.server.modules.notification.dto.UpdateNotificationPreferencesRequest;
import com.clubee.server.modules.notification.entity.NotificationPreference;
import com.clubee.server.modules.notification.repository.NotificationPreferenceRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class NotificationPreferenceServiceTest {

	private final UUID meId = UUID.randomUUID();

	@Mock
	private NotificationPreferenceRepository repository;

	private NotificationPreferenceService service;

	@BeforeEach
	void setUp() {
		service = new NotificationPreferenceService(repository);
	}

	@Test
	void defaultsAreAllOnAtVersionZero() {
		when(repository.findByAccountId(meId)).thenReturn(Optional.empty());

		NotificationPreferencesResponse response = service.get(meId);

		assertThat(response.version()).isZero();
		assertThat(response.updatedAt()).isNull();
		assertThat(response.categories()).extracting(ChannelPreferenceResponse::category)
			.containsExactlyElementsOf(NotificationChannels.PREFERENCE_CATEGORIES);
		assertThat(response.categories()).allMatch(channel -> channel.email() && channel.push());
	}

	@Test
	void staleVersionIsCheckedBeforeContent() {
		when(repository.findByAccountId(meId)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.update(meId, new UpdateNotificationPreferencesRequest(List.of(), 3L)))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VERSION_CONFLICT));
		verify(repository, never()).saveAndFlush(any());
	}

	@Test
	void everyCategoryMustBeSentOnceWithBooleans() {
		when(repository.findByAccountId(meId)).thenReturn(Optional.empty());
		List<UpdateNotificationPreferencesRequest.Channel> missing = all(true).subList(0, 9);
		List<UpdateNotificationPreferencesRequest.Channel> duplicated = new ArrayList<>(missing);
		duplicated.add(missing.getFirst());
		List<UpdateNotificationPreferencesRequest.Channel> notBoolean = new ArrayList<>(all(true));
		notBoolean.set(0, new UpdateNotificationPreferencesRequest.Channel("ANNOUNCEMENT", "false", true));

		for (List<UpdateNotificationPreferencesRequest.Channel> channels : List.of(missing, duplicated, notBoolean)) {
			assertThatThrownBy(() -> service.update(meId, new UpdateNotificationPreferencesRequest(channels, 0L)))
				.isInstanceOfSatisfying(BusinessException.class, error -> {
					assertThat(error.getFieldErrorKeys()).containsOnlyKeys("categories");
					assertThat(error.getDetailKey()).isEqualTo("validation.notification.preferences");
				});
		}
	}

	@Test
	void savingBumpsVersionAndKeepsChoices() {
		when(repository.findByAccountId(meId)).thenReturn(Optional.empty());
		when(repository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
		List<UpdateNotificationPreferencesRequest.Channel> channels = new ArrayList<>(all(true));
		channels.set(4, new UpdateNotificationPreferencesRequest.Channel("FINANCE", false, true));

		NotificationPreferencesResponse response = service.update(meId,
			new UpdateNotificationPreferencesRequest(channels, 0L));

		assertThat(response.version()).isEqualTo(1);
		assertThat(response.categories().get(4)).isEqualTo(new ChannelPreferenceResponse(NotificationCategory.FINANCE,
			false, true));
		NotificationPreference stored = NotificationPreference.of(meId);
		stored.change(java.util.Map.of());
		when(repository.findByAccountId(meId)).thenReturn(Optional.of(stored));
		assertThatThrownBy(() -> service.update(meId, new UpdateNotificationPreferencesRequest(channels, 0L)))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VERSION_CONFLICT));
	}

	@Test
	void concurrentFirstSaveIsAVersionConflict() {
		when(repository.findByAccountId(meId)).thenReturn(Optional.empty());
		when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicate"));

		assertThatThrownBy(() -> service.update(meId, new UpdateNotificationPreferencesRequest(all(true), 0L)))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VERSION_CONFLICT);
				assertThat(error.getDetailKey()).isEqualTo("error.notification.version.preferences");
			});
	}

	private static List<UpdateNotificationPreferencesRequest.Channel> all(boolean value) {
		return NotificationChannels.PREFERENCE_CATEGORIES.stream()
			.map(category -> new UpdateNotificationPreferencesRequest.Channel(category.name(), value, value))
			.toList();
	}

}
