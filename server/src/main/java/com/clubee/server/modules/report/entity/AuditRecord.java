package com.clubee.server.modules.report.entity;

import com.clubee.server.common.entity.BaseEntity;
import com.clubee.server.modules.report.api.AuditEntry;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.Getter;

@Entity
@Getter
@Table(name = "business_audit_log")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuditRecord extends BaseEntity {

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "actor_id", nullable = false, updatable = false)
	private UUID actorId;

	@Column(nullable = false, updatable = false, length = 100)
	private String action;

	@Column(name = "target_type", nullable = false, updatable = false, length = 100)
	private String targetType;

	@Column(name = "target_id", nullable = false, updatable = false)
	private UUID targetId;

	@Column(updatable = false, length = 500)
	private String reason;

	@Column(name = "before_value", updatable = false, columnDefinition = "text")
	private String beforeValue;

	@Column(name = "after_value", updatable = false, columnDefinition = "text")
	private String afterValue;

	public static AuditRecord from(AuditEntry entry) {
		AuditRecord record = new AuditRecord();
		record.clubId = entry.clubId();
		record.actorId = entry.actorId();
		record.action = entry.action();
		record.targetType = entry.targetType();
		record.targetId = entry.targetId();
		record.reason = entry.reason();
		record.beforeValue = entry.beforeValue();
		record.afterValue = entry.afterValue();
		return record;
	}

}
