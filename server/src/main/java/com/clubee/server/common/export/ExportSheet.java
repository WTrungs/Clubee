package com.clubee.server.common.export;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record ExportSheet(String name, List<String> columns, List<List<Object>> rows) {

	public ExportSheet {
		columns = List.copyOf(columns);
		rows = rows.stream().map(row -> Collections.unmodifiableList(new ArrayList<>(row))).toList();
	}

	ExportSheet withoutEmptyColumns() {
		if (rows.isEmpty()) {
			return this;
		}
		List<Integer> kept = new ArrayList<>();
		for (int index = 0; index < columns.size(); index++) {
			int column = index;
			if (rows.stream().anyMatch(row -> !blank(column < row.size() ? row.get(column) : null))) {
				kept.add(index);
			}
		}
		return new ExportSheet(name, kept.stream().map(columns::get).toList(), rows.stream()
			.map(row -> kept.stream().map(index -> index < row.size() ? row.get(index) : null).toList())
			.toList());
	}

	private static boolean blank(Object cell) {
		return cell == null || cell instanceof String text && text.isEmpty();
	}

}
