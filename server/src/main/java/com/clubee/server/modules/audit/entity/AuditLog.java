package com.clubee.server.modules.audit.entity;

import com.clubee.server.common.entity.JsonObjectConverter;
import com.clubee.server.modules.audit.api.AuditObjectType;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.Immutable;

@Getter
@Entity
@Immutable
@Table(name = "audit_log")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuditLog {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	@Column(nullable = false, updatable = false)
	private UUID id;

	@Column(insertable = false, updatable = false)
	private Long seq;

	@Column(name = "occurred_at", nullable = false, updatable = false)
	private Instant occurredAt;

	@Column(name = "actor_id", nullable = false, updatable = false)
	private UUID actorId;

	@Column(name = "actor_name", nullable = false, updatable = false)
	private String actorName;

	@Column(name = "club_id", updatable = false)
	private UUID clubId;

	@Column(nullable = false, updatable = false)
	private String action;

	@Enumerated(EnumType.STRING)
	@Column(name = "object_type", nullable = false, updatable = false)
	private AuditObjectType objectType;

	@Column(name = "object_id", nullable = false, updatable = false)
	private String objectId;

	@Column(name = "object_label", nullable = false, updatable = false)
	private String objectLabel;

	@Convert(converter = JsonObjectConverter.class)
	@ColumnTransformer(write = "?::json")
	@Column(name = "before_data", updatable = false)
	private Map<String, Object> before;

	@Convert(converter = JsonObjectConverter.class)
	@ColumnTransformer(write = "?::json")
	@Column(name = "after_data", updatable = false)
	private Map<String, Object> after;

	@Column(updatable = false)
	private String reason;

	@Convert(converter = JsonObjectConverter.class)
	@ColumnTransformer(write = "?::json")
	@Column(nullable = false, updatable = false)
	private Map<String, Object> names;

	public static AuditLog of(Instant occurredAt, UUID actorId, String actorName, UUID clubId, String action,
		AuditObjectType objectType, String objectId, String objectLabel, Map<String, Object> before,
		Map<String, Object> after, String reason, Map<String, Object> names) {
		AuditLog log = new AuditLog();
		log.occurredAt = occurredAt;
		log.actorId = actorId;
		log.actorName = actorName;
		log.clubId = clubId;
		log.action = action;
		log.objectType = objectType;
		log.objectId = objectId;
		log.objectLabel = objectLabel;
		log.before = before;
		log.after = after;
		log.reason = reason;
		log.names = names;
		return log;
	}

}
