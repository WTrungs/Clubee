package com.clubee.server.modules.asset.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "asset_history")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AssetHistory extends BaseEntity {

	@Column(name = "asset_id", nullable = false, updatable = false)
	private UUID assetId;

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "actor_id", nullable = false, updatable = false)
	private UUID actorId;

	@Column(name = "actor_name", nullable = false, updatable = false, length = 100)
	private String actorName;

	@Enumerated(EnumType.STRING)
	@Column(name = "kind", nullable = false, updatable = false, length = 20)
	private AssetHistoryKind kind;

	@Column(name = "summary", nullable = false, updatable = false, length = 500)
	private String summary;

	@Column(name = "note", updatable = false, length = 500)
	private String note;

	@Column(name = "occurred_at", nullable = false, updatable = false)
	private Instant occurredAt;

	public static AssetHistory record(
			UUID assetId,
			UUID clubId,
			UUID actorId,
			String actorName,
			AssetHistoryKind kind,
			String summary,
			String note,
			Instant occurredAt) {
		AssetHistory entry = new AssetHistory();
		entry.assetId = assetId;
		entry.clubId = clubId;
		entry.actorId = actorId;
		entry.actorName = actorName;
		entry.kind = kind;
		entry.summary = summary;
		entry.note = note;
		entry.occurredAt = occurredAt;
		return entry;
	}

}
