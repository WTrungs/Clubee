package com.clubee.server.modules.asset.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "asset_incident_photo")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AssetIncidentPhoto extends BaseEntity {

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "file_id", nullable = false, updatable = false)
	private UUID fileId;

	@Column(name = "incident_id")
	private UUID incidentId;

	@Column(name = "file_name", nullable = false, updatable = false, length = 255)
	private String fileName;

	@Column(name = "uploaded_by", nullable = false, updatable = false)
	private UUID uploadedBy;

	public static AssetIncidentPhoto upload(UUID clubId, UUID fileId, String fileName, UUID uploadedBy) {
		AssetIncidentPhoto photo = new AssetIncidentPhoto();
		photo.clubId = clubId;
		photo.fileId = fileId;
		photo.fileName = fileName;
		photo.uploadedBy = uploadedBy;
		return photo;
	}

	public void attachTo(UUID incidentId) {
		this.incidentId = incidentId;
	}

	public boolean isUsed() {
		return incidentId != null;
	}

}
