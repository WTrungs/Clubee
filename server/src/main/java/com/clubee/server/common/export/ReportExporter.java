package com.clubee.server.common.export;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.util.WorkbookUtil;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.openpdf.text.Document;
import org.openpdf.text.DocumentException;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class ReportExporter {

	static final String EMPTY_TABLE = "Không có dữ liệu.";

	private static final int LANDSCAPE_COLUMNS = 5;

	private static final float MARGIN = 36f;

	private static final byte[] HEADER_FILL = { (byte) 0xE8, (byte) 0xEE, (byte) 0xF7 };

	private static final Color PDF_HEADER_FILL = new Color(0xE8, 0xEE, 0xF7);

	private static final Color PDF_MUTED = new Color(0x55, 0x55, 0x55);

	private static final Color PDF_RULE = new Color(0xD9, 0xD9, 0xD9);

	private volatile Fonts fonts;

	public ExportedFile export(ExportDocument document, ExportFormat format, LocalDate today) {
		ExportDocument trimmed = new ExportDocument(document.title(), document.subtitle(), document.details(),
			document.fileBase(), document.sheets().stream().map(ExportSheet::withoutEmptyColumns).toList());
		byte[] content = format == ExportFormat.XLSX ? xlsx(trimmed) : pdf(trimmed);
		return new ExportedFile(content, document.fileBase() + "-" + today + "." + format.extension(),
			format.contentType());
	}

	private static byte[] xlsx(ExportDocument document) {
		try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			XSSFCellStyle titleStyle = workbook.createCellStyle();
			XSSFFont titleFont = workbook.createFont();
			titleFont.setBold(true);
			titleFont.setFontHeightInPoints((short) 14);
			titleStyle.setFont(titleFont);
			XSSFCellStyle subtitleStyle = workbook.createCellStyle();
			XSSFFont subtitleFont = workbook.createFont();
			subtitleFont.setItalic(true);
			subtitleFont.setColor(new XSSFColor(new byte[] { 0x55, 0x55, 0x55 }));
			subtitleStyle.setFont(subtitleFont);
			XSSFCellStyle headerStyle = workbook.createCellStyle();
			XSSFFont headerFont = workbook.createFont();
			headerFont.setBold(true);
			headerStyle.setFont(headerFont);
			headerStyle.setFillForegroundColor(new XSSFColor(HEADER_FILL));
			headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
			Map<Integer, XSSFCellStyle> fillStyles = new HashMap<>();
			Set<String> usedNames = new HashSet<>();
			for (int index = 0; index < document.sheets().size(); index++) {
				ExportSheet sheet = document.sheets().get(index);
				XSSFSheet worksheet = workbook.createSheet(sheetName(sheet.name(), index, usedNames));
				int rowIndex = 0;
				text(worksheet.createRow(rowIndex++), 0, document.title(), titleStyle);
				if (present(document.subtitle())) {
					text(worksheet.createRow(rowIndex++), 0, document.subtitle(), subtitleStyle);
				}
				for (String detail : document.details()) {
					worksheet.createRow(rowIndex++).createCell(0).setCellValue(detail);
				}
				rowIndex++;
				XSSFRow header = worksheet.createRow(rowIndex++);
				for (int column = 0; column < sheet.columns().size(); column++) {
					text(header, column, sheet.columns().get(column), headerStyle);
				}
				int firstRow = rowIndex;
				for (List<Object> row : sheet.rows()) {
					XSSFRow added = worksheet.createRow(rowIndex++);
					for (int column = 0; column < row.size(); column++) {
						Object value = row.get(column);
						XSSFCell cell = added.createCell(column);
						if (value instanceof Number number) {
							cell.setCellValue(number.doubleValue());
						}
						else {
							cell.setCellValue(value == null ? "" : value.toString());
						}
					}
				}
				for (ExportFill fill : sheet.fills()) {
					worksheet.getRow(firstRow + fill.row()).getCell(fill.column())
						.setCellStyle(fillStyles.computeIfAbsent(fill.rgb(), rgb -> filled(workbook, rgb)));
				}
				for (int column = 0; column < sheet.columns().size(); column++) {
					int fitted = Math.min(Math.max(longest(sheet, column) + 2, 10), 50);
					worksheet.setColumnWidth(column, sheet.widthOf(column).orElse(fitted) * 256);
				}
			}
			workbook.write(out);
			return out.toByteArray();
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	private byte[] pdf(ExportDocument document) {
		Fonts loaded = fonts();
		Font titleFont = new Font(loaded.semiBold(), 15f);
		Font subtitleFont = new Font(loaded.regular(), 9.5f, Font.NORMAL, PDF_MUTED);
		Font sheetFont = new Font(loaded.semiBold(), 11f);
		Font headerFont = new Font(loaded.semiBold(), 8.5f);
		Font cellFont = new Font(loaded.regular(), 8.5f);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		List<ExportSheet> sheets = document.sheets().isEmpty()
			? List.of(new ExportSheet("", List.of(), List.of()))
			: document.sheets();
		Document pdf = new Document(pageOf(sheets.getFirst()), MARGIN, MARGIN, MARGIN, MARGIN);
		try {
			PdfWriter.getInstance(pdf, out);
			pdf.addTitle(document.title());
			pdf.open();
			for (int index = 0; index < sheets.size(); index++) {
				ExportSheet sheet = sheets.get(index);
				if (index > 0) {
					pdf.setPageSize(pageOf(sheet));
					pdf.newPage();
				}
				pdf.add(new Paragraph(document.title(), titleFont));
				if (present(document.subtitle())) {
					pdf.add(new Paragraph(document.subtitle(), subtitleFont));
				}
				for (String detail : document.details()) {
					pdf.add(new Paragraph(detail, cellFont));
				}
				Paragraph name = new Paragraph(sheet.name(), sheetFont);
				name.setSpacingBefore(10f);
				name.setSpacingAfter(6f);
				pdf.add(name);
				if (!sheet.columns().isEmpty()) {
					pdf.add(table(sheet, headerFont, cellFont));
				}
			}
			pdf.close();
			return out.toByteArray();
		}
		catch (DocumentException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static PdfPTable table(ExportSheet sheet, Font headerFont, Font cellFont) throws DocumentException {
		int columns = sheet.columns().size();
		PdfPTable table = new PdfPTable(columns);
		table.setWidthPercentage(100f);
		float[] widths = new float[columns];
		for (int column = 0; column < columns; column++) {
			widths[column] = Math.min(Math.max(longest(sheet, column), 4), 40);
		}
		table.setWidths(widths);
		table.setHeaderRows(1);
		for (String label : sheet.columns()) {
			PdfPCell cell = cell(label, headerFont);
			cell.setBackgroundColor(PDF_HEADER_FILL);
			table.addCell(cell);
		}
		if (sheet.rows().isEmpty()) {
			PdfPCell empty = cell(EMPTY_TABLE, cellFont);
			empty.setColspan(columns);
			table.addCell(empty);
		}
		for (List<Object> row : sheet.rows()) {
			for (int column = 0; column < columns; column++) {
				Object value = column < row.size() ? row.get(column) : null;
				PdfPCell cell = cell(value == null ? "" : value.toString(), cellFont);
				if (value instanceof Number) {
					cell.setHorizontalAlignment(Element.ALIGN_RIGHT);
				}
				table.addCell(cell);
			}
		}
		return table;
	}

	private static PdfPCell cell(String text, Font font) {
		PdfPCell cell = new PdfPCell(new Phrase(text, font));
		cell.setPadding(3f);
		cell.setBorder(Rectangle.BOTTOM);
		cell.setBorderColor(PDF_RULE);
		cell.setBorderWidth(0.4f);
		return cell;
	}

	private static Rectangle pageOf(ExportSheet sheet) {
		return sheet.columns().size() > LANDSCAPE_COLUMNS ? PageSize.A4.rotate() : PageSize.A4;
	}

	private Fonts fonts() {
		Fonts loaded = fonts;
		if (loaded == null) {
			synchronized (this) {
				loaded = fonts;
				if (loaded == null) {
					loaded = new Fonts(font("fonts/beVietnamProRegular.ttf"), font("fonts/beVietnamProSemiBold.ttf"));
					fonts = loaded;
				}
			}
		}
		return loaded;
	}

	private static BaseFont font(String path) {
		try (InputStream input = new ClassPathResource(path).getInputStream()) {
			byte[] bytes = input.readAllBytes();
			return BaseFont.createFont(path.substring(path.lastIndexOf('/') + 1), BaseFont.IDENTITY_H,
				BaseFont.EMBEDDED, false, bytes, null);
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
		catch (DocumentException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static String sheetName(String name, int index, Set<String> used) {
		String safe = WorkbookUtil.createSafeSheetName(name == null ? "" : name.strip(), ' ').strip();
		String base = safe.isEmpty() ? "Sheet " + (index + 1) : safe;
		String candidate = base;
		for (int suffix = 2; !used.add(candidate.toLowerCase(Locale.ROOT)); suffix++) {
			String tail = " (" + suffix + ")";
			candidate = base.substring(0, Math.min(base.length(), 31 - tail.length())) + tail;
		}
		return candidate;
	}

	private static XSSFCellStyle filled(XSSFWorkbook workbook, int rgb) {
		XSSFCellStyle style = workbook.createCellStyle();
		style.setFillForegroundColor(
			new XSSFColor(new byte[] { (byte) (rgb >> 16), (byte) (rgb >> 8), (byte) rgb }));
		style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
		return style;
	}

	private static void text(XSSFRow row, int column, String value, CellStyle style) {
		XSSFCell cell = row.createCell(column);
		cell.setCellValue(value);
		cell.setCellStyle(style);
	}

	private static int longest(ExportSheet sheet, int column) {
		int longest = sheet.columns().get(column).length();
		for (List<Object> row : sheet.rows()) {
			Object value = column < row.size() ? row.get(column) : null;
			longest = Math.max(longest, value == null ? 0 : value.toString().length());
		}
		return longest;
	}

	private static boolean present(String value) {
		return value != null && !value.isBlank();
	}

	private record Fonts(BaseFont regular, BaseFont semiBold) {
	}

}
