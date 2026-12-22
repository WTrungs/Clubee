package com.clubee.server.common.export;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

public record ExportedSheet(String name, List<String> heading, List<List<String>> table, List<List<String>> fills,
	List<Integer> widths) {

	public static ExportedSheet read(byte[] content) throws IOException {
		try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(content))) {
			XSSFSheet sheet = workbook.getSheetAt(0);
			DataFormatter formatter = new DataFormatter();
			List<String> heading = new ArrayList<>();
			int index = 0;
			for (; sheet.getRow(index) != null; index++) {
				heading.add(sheet.getRow(index).getCell(0).getStringCellValue());
			}
			int columns = sheet.getRow(index + 1).getLastCellNum();
			List<List<String>> table = new ArrayList<>();
			List<List<String>> fills = new ArrayList<>();
			for (int line = index + 1; line <= sheet.getLastRowNum(); line++) {
				XSSFRow row = sheet.getRow(line);
				List<String> texts = new ArrayList<>();
				List<String> colors = new ArrayList<>();
				for (int column = 0; column < columns; column++) {
					texts.add(formatter.formatCellValue(row.getCell(column)));
					colors.add(fillOf(row.getCell(column)));
				}
				table.add(texts);
				fills.add(colors);
			}
			List<Integer> widths = new ArrayList<>();
			for (int column = 0; column < columns; column++) {
				widths.add(sheet.getColumnWidth(column) / 256);
			}
			return new ExportedSheet(sheet.getSheetName(), heading, table, fills, widths);
		}
	}

	public List<String> header() {
		return table.getFirst();
	}

	public List<List<String>> rows() {
		return table.subList(1, table.size());
	}

	public List<String> fillsOfRow(int row) {
		return fills.get(row + 1);
	}

	private static String fillOf(XSSFCell cell) {
		if (cell == null || cell.getCellStyle().getFillPattern() != FillPatternType.SOLID_FOREGROUND) {
			return "";
		}
		return cell.getCellStyle().getFillForegroundColorColor().getARGBHex().substring(2);
	}

}
