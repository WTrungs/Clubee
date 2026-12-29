package com.clubee.server.common.export;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.OptionalInt;

public record ExportSheet(String name, List<String> columns, List<List<Object>> rows, ExportLayout layout) {

	public ExportSheet {
		columns = List.copyOf(columns);
		rows = rows.stream().map(row -> Collections.unmodifiableList(new ArrayList<>(row))).toList();
	}

	public ExportSheet(String name, List<String> columns, List<List<Object>> rows) {
		this(name, columns, rows, null);
	}

	ExportSheet withoutEmptyColumns() {
		if (layout != null || rows.isEmpty()) {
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

	OptionalInt widthOf(int column) {
		return layout == null || column >= layout.widths().size()
			? OptionalInt.empty()
			: OptionalInt.of(layout.widths().get(column));
	}

	List<ExportFill> fills() {
		return layout == null ? List.of() : layout.fills();
	}

	private static boolean blank(Object cell) {
		return cell == null || cell instanceof String text && text.isEmpty();
	}

}
