package com.clubee.server.common.export;

import java.util.List;

public record ExportDocument(String title, String subtitle, String fileBase, List<ExportSheet> sheets) {

	public ExportDocument {
		sheets = List.copyOf(sheets);
	}

}
