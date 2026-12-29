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
@Table(name = "asset_incident")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AssetIncident extends BaseEntity {

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "asset_id", nullable = false, updatable = false)
	private UUID assetId;

	@Column(name = "asset_name", nullable = false, updatable = false, length = 120)
	private String assetName;

	@Column(name = "loan_id", updatable = false)
	private UUID loanId;

	@Column(name = "borrower_id", updatable = false)
	private UUID borrowerId;

	@Column(name = "borrower_name", updatable = false, length = 100)
	private String borrowerName;

	@Enumerated(EnumType.STRING)
	@Column(name = "kind", nullable = false, updatable = false, length = 20)
	private IncidentKind kind;

	@Column(name = "quantity", nullable = false, updatable = false)
	private int quantity;

	@Column(name = "description", nullable = false, updatable = false, length = 500)
	private String description;

	@Enumerated(EnumType.STRING)
	@Column(name = "resolution", nullable = false, updatable = false, length = 20)
	private IncidentResolution resolution;

	@Column(name = "resolution_note", updatable = false, length = 500)
	private String resolutionNote;

	@Column(name = "reported_by", nullable = false, updatable = false)
	private UUID reportedBy;

	@Column(name = "reported_by_name", nullable = false, updatable = false, length = 100)
	private String reportedByName;

	@Column(name = "reported_at", nullable = false, updatable = false)
	private Instant reportedAt;

	public static AssetIncident record(
			UUID clubId,
			UUID assetId,
			String assetName,
			UUID loanId,
			UUID borrowerId,
			String borrowerName,
			IncidentKind kind,
			int quantity,
			String description,
			IncidentResolution resolution,
			String resolutionNote,
			UUID reportedBy,
			String reportedByName,
			Instant reportedAt) {
		AssetIncident incident = new AssetIncident();
		incident.clubId = clubId;
		incident.assetId = assetId;
		incident.assetName = assetName;
		incident.loanId = loanId;
		incident.borrowerId = borrowerId;
		incident.borrowerName = borrowerName;
		incident.kind = kind;
		incident.quantity = quantity;
		incident.description = description;
		incident.resolution = resolution;
		incident.resolutionNote = resolutionNote;
		incident.reportedBy = reportedBy;
		incident.reportedByName = reportedByName;
		incident.reportedAt = reportedAt;
		return incident;
	}

}
