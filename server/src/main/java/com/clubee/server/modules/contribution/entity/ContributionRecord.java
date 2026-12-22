package com.clubee.server.modules.contribution.entity;

import com.clubee.server.common.entity.BaseEntity;
import com.clubee.server.modules.contribution.api.ContributionRefType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "contribution_record")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ContributionRecord extends BaseEntity {

	public static final int LABEL_MAX = 300;

	public static final String MANUAL_LABEL = "Điều chỉnh thủ công";

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, length = 20)
	private ContributionSource source;

	@Enumerated(EnumType.STRING)
	@Column(name = "ref_type", updatable = false, length = 10)
	private ContributionRefType refType;

	@Column(name = "ref_id", updatable = false)
	private UUID refId;

	@Column(name = "ref_day", updatable = false)
	private LocalDate refDay;

	@Column(name = "ref_label", nullable = false, updatable = false, length = LABEL_MAX)
	private String refLabel;

	@Column(nullable = false, updatable = false, length = LABEL_MAX)
	private String detail;

	@Column(nullable = false, updatable = false)
	private int points;

	@Column(name = "recorded_at", nullable = false, updatable = false)
	private Instant recordedAt;

	@Column(name = "rule_set_id", updatable = false)
	private UUID ruleSetId;

	@Column(name = "adjusted_by", updatable = false)
	private UUID adjustedBy;

	@Column(updatable = false, length = 500)
	private String reason;

	public static ContributionRecord manual(UUID clubId, UUID accountId, int points, String reason, UUID adjustedBy,
		Instant at) {
		ContributionRecord record = new ContributionRecord();
		record.clubId = clubId;
		record.accountId = accountId;
		record.source = ContributionSource.MANUAL;
		record.refLabel = MANUAL_LABEL;
		record.detail = points > 0 ? "Cộng điểm" : "Trừ điểm";
		record.points = points;
		record.recordedAt = at;
		record.adjustedBy = adjustedBy;
		record.reason = reason;
		return record;
	}

	public static ContributionRecord automatic(UUID clubId, UUID accountId, ContributionSource source,
		ContributionRefType refType, UUID refId, LocalDate refDay, String refLabel, String detail, int points,
		UUID ruleSetId, Instant at) {
		ContributionRecord record = new ContributionRecord();
		record.clubId = clubId;
		record.accountId = accountId;
		record.source = source;
		record.refType = refType;
		record.refId = refId;
		record.refDay = refDay;
		record.refLabel = truncate(refLabel);
		record.detail = truncate(detail);
		record.points = points;
		record.ruleSetId = ruleSetId;
		record.recordedAt = at;
		return record;
	}

	private static String truncate(String value) {
		String text = value == null ? "" : value.strip();
		if (text.codePointCount(0, text.length()) <= LABEL_MAX) {
			return text;
		}
		return text.substring(0, text.offsetByCodePoints(0, LABEL_MAX));
	}

}
