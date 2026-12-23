package com.clubee.server.common.export;

import java.util.List;

public record ExportLayout(List<Integer> widths, List<ExportFill> fills) {

	public ExportLayout {
		widths = List.copyOf(widths);
		fills = List.copyOf(fills);
	}

}
