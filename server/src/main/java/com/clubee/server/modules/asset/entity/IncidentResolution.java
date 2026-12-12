package com.clubee.server.modules.asset.entity;

public enum IncidentResolution {

	REPAIR("Sửa chữa"),
	COMPENSATE("Người mượn đền bù"),
	DISPOSE("Thanh lý"),
	RECORD("Ghi nhận");

	private final String label;

	IncidentResolution(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}

}
