package com.clubee.server.common.export;

import java.util.List;

public record ExportDocument(
		String title,
		String subtitle,
		List<String> details,
		String fileBase,
		List<ExportSheet> sheets) {

	public ExportDocument {
		details = List.copyOf(details);
		sheets = List.copyOf(sheets);
	}

	public ExportDocument(String title, String subtitle, String fileBase, List<ExportSheet> sheets) {
		this(title, subtitle, List.of(), fileBase, sheets);
	}

}
