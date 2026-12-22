package com.clubee.server.modules.asset.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "asset")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Asset extends BaseEntity {

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "name", nullable = false, length = 120)
	private String name;

	@Enumerated(EnumType.STRING)
	@Column(name = "category", nullable = false, length = 30)
	private AssetCategory category;

	@Column(name = "unit_value")
	private Long unitValue;

	@Column(name = "location", nullable = false, length = 120)
	private String location;

	@Column(name = "custodian_id")
	private UUID custodianId;

	@Column(name = "note", nullable = false, length = 500)
	private String note;

	@Column(name = "good_qty", nullable = false)
	private int goodQty;

	@Column(name = "damaged_qty", nullable = false)
	private int damagedQty;

	@Column(name = "lost_qty", nullable = false)
	private int lostQty;

	@Column(name = "disposed_qty", nullable = false)
	private int disposedQty;

	@Column(name = "search_text", nullable = false)
	private String searchText;

	@Column(name = "created_by", nullable = false, updatable = false)
	private UUID createdBy;

	public static Asset create(
			UUID clubId,
			String name,
			AssetCategory category,
			Long unitValue,
			String location,
			UUID custodianId,
			String note,
			int goodQty,
			int damagedQty,
			int lostQty,
			int disposedQty,
			UUID createdBy) {
		Asset asset = new Asset();
		asset.clubId = clubId;
		asset.name = name;
		asset.category = category;
		asset.unitValue = unitValue;
		asset.location = location;
		asset.custodianId = custodianId;
		asset.note = note;
		asset.goodQty = goodQty;
		asset.damagedQty = damagedQty;
		asset.lostQty = lostQty;
		asset.disposedQty = disposedQty;
		asset.createdBy = createdBy;
		asset.refreshSearchText();
		return asset;
	}

	public void update(
			String name,
			AssetCategory category,
			Long unitValue,
			String location,
			UUID custodianId,
			String note,
			int goodQty,
			int damagedQty,
			int lostQty,
			int disposedQty) {
		this.name = name;
		this.category = category;
		this.unitValue = unitValue;
		this.location = location;
		this.custodianId = custodianId;
		this.note = note;
		this.goodQty = goodQty;
		this.damagedQty = damagedQty;
		this.lostQty = lostQty;
		this.disposedQty = disposedQty;
		refreshSearchText();
	}

	public void recordDamageOrLoss(int damagedDelta, int lostDelta) {
		int broken = damagedDelta + lostDelta;
		this.goodQty -= broken;
		this.damagedQty += damagedDelta;
		this.lostQty += lostDelta;
	}

	public int totalQuantity() {
		return goodQty + damagedQty + lostQty + disposedQty;
	}

	public int heldQuantity() {
		return goodQty + damagedQty;
	}

	private void refreshSearchText() {
		this.searchText = AssetSearchText.normalize(name + " " + location);
	}

}
