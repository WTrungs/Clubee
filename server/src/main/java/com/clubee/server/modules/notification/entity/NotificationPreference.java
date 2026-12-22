package com.clubee.server.modules.notification.entity;

import com.clubee.server.common.entity.BaseEntity;
import com.clubee.server.common.entity.JsonObjectConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnTransformer;

@Getter
@Entity
@Table(name = "notification_preference")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationPreference extends BaseEntity {

	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	@Convert(converter = JsonObjectConverter.class)
	@ColumnTransformer(write = "?::json")
	@Column(nullable = false)
	private Map<String, Object> channels;

	@Column(nullable = false)
	private long revision;

	public static NotificationPreference of(UUID accountId) {
		NotificationPreference preference = new NotificationPreference();
		preference.accountId = accountId;
		preference.channels = Map.of();
		return preference;
	}

	public void change(Map<String, Object> values) {
		channels = new LinkedHashMap<>(values);
		revision++;
	}

}
