package com.clubee.server.modules.term.entity;

import com.clubee.server.common.entity.BaseEntity;
import com.clubee.server.modules.account.api.PersonName;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Getter
@Entity
@Table(name = "term_extension")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TermExtension extends BaseEntity {

	@Column(name = "term_id", nullable = false, updatable = false)
	private UUID termId;
	@Column(name = "from_end_on", nullable = false, updatable = false)
	private LocalDate fromEndOn;
	@Column(name = "to_end_on", nullable = false, updatable = false)
	private LocalDate toEndOn;
	@Column(nullable = false, length = 500, updatable = false)
	private String reason;
	@Column(name = "extended_by", nullable = false, updatable = false)
	private UUID extendedBy;
	@Column(name = "actor_name", nullable = false, updatable = false)
	private String actorName;
	@Column(name = "extended_at", nullable = false, updatable = false)
	private Instant extendedAt;
	@Column(name = "moved_positions", nullable = false, updatable = false)
	private int movedPositions;
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "position_ids", nullable = false, updatable = false, columnDefinition = "jsonb")
	private List<UUID> positionIds;

	public static TermExtension recorded(UUID termId, LocalDate from, LocalDate to, String reason,
			PersonName actor, Instant at, List<UUID> positions) {
		var result = new TermExtension();
		result.termId = termId;
		result.fromEndOn = from;
		result.toEndOn = to;
		result.reason = reason;
		result.extendedBy = actor.id();
		result.actorName = actor.fullName();
		result.extendedAt = at;
		result.positionIds = List.copyOf(positions);
		result.movedPositions = positions.size();
		return result;
	}

}
