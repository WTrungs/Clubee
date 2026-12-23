package com.clubee.server.modules.statistics;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

public final class ExportReader {

	private static final int HEADER_ROW = 3;

	private ExportReader() {
	}

	public static List<String> sheets(byte[] content) throws IOException {
		try (XSSFWorkbook workbook = open(content)) {
			List<String> names = new ArrayList<>();
			workbook.forEach(sheet -> names.add(sheet.getSheetName()));
			return names;
		}
	}

	public static List<String> heading(byte[] content, String sheet) throws IOException {
		try (XSSFWorkbook workbook = open(content)) {
			XSSFSheet found = workbook.getSheet(sheet);
			return List.of(text(found.getRow(0).getCell(0)), text(found.getRow(1).getCell(0)));
		}
	}

	public static List<List<String>> table(byte[] content, String sheet) throws IOException {
		try (XSSFWorkbook workbook = open(content)) {
			XSSFSheet found = workbook.getSheet(sheet);
			int columns = found.getRow(HEADER_ROW).getLastCellNum();
			List<List<String>> rows = new ArrayList<>();
			for (int index = HEADER_ROW; index <= found.getLastRowNum(); index++) {
				rows.add(cells(found.getRow(index), columns));
			}
			return rows;
		}
	}

	private static List<String> cells(Row row, int columns) {
		List<String> cells = new ArrayList<>();
		for (int column = 0; column < columns; column++) {
			cells.add(row == null ? "" : text(row.getCell(column)));
		}
		return cells;
	}

	private static String text(Cell cell) {
		if (cell == null) {
			return "";
		}
		return cell.getCellType() == CellType.NUMERIC
			? BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString()
			: cell.getStringCellValue();
	}

	private static XSSFWorkbook open(byte[] content) throws IOException {
		return new XSSFWorkbook(new ByteArrayInputStream(content));
	}

}
