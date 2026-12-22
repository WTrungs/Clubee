package com.clubee.server.common.export;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

class ReportExporterTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 18);

	private final ReportExporter exporter = new ReportExporter();

	private final ExportDocument document = new ExportDocument("Báo cáo điểm đóng góp - CLB Guitar",
		"Kỳ Tháng 12/2026 (01/12/2026 – 31/12/2026)", "diem-dong-gop-clb-guitar", List.of(
			new ExportSheet("Tổng hợp", List.of("Hạng", "Họ tên", "Ban", "Tổng", "Điểm danh", "Công việc"), List.of(
				row(1, "Đỗ Thị Bình", null, 15L, 15L, 0L),
				row(2, "Nguyễn Văn An", "", 10L, 5L, 5L))),
			new ExportSheet("Chi tiết: tháng 12/2026 [bản đầy đủ]", List.of("Thời điểm", "Điểm"), List.of())));

	@Test
	void xlsxHasTitleHeaderNumbersAndDropsEmptyColumns() throws Exception {
		ExportedFile file = exporter.export(document, ExportFormat.XLSX, TODAY);

		assertThat(file.fileName()).isEqualTo("diem-dong-gop-clb-guitar-2026-12-18.xlsx");
		assertThat(file.contentType()).isEqualTo(
			"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
		try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(file.content()))) {
			assertThat(workbook.getNumberOfSheets()).isEqualTo(2);
			XSSFSheet summary = workbook.getSheetAt(0);
			assertThat(summary.getSheetName()).isEqualTo("Tổng hợp");
			assertThat(summary.getRow(0).getCell(0).getStringCellValue())
				.isEqualTo("Báo cáo điểm đóng góp - CLB Guitar");
			assertThat(summary.getRow(1).getCell(0).getStringCellValue()).startsWith("Kỳ Tháng 12/2026");
			assertThat(texts(summary.getRow(3))).containsExactly("Hạng", "Họ tên", "Tổng", "Điểm danh", "Công việc");
			Row first = summary.getRow(4);
			assertThat(first.getCell(0).getCellType()).isEqualTo(CellType.NUMERIC);
			assertThat(first.getCell(0).getNumericCellValue()).isEqualTo(1);
			assertThat(first.getCell(1).getStringCellValue()).isEqualTo("Đỗ Thị Bình");
			assertThat(first.getCell(4).getNumericCellValue()).isZero();
			assertThat(workbook.getFontAt(summary.getRow(3).getCell(0).getCellStyle().getFontIndex()).getBold()).isTrue();
			XSSFSheet detail = workbook.getSheetAt(1);
			assertThat(detail.getSheetName()).hasSizeLessThanOrEqualTo(31).startsWith("Chi tiết");
			assertThat(texts(detail.getRow(3))).containsExactly("Thời điểm", "Điểm");
			assertThat(detail.getLastRowNum()).isEqualTo(3);
		}
	}

	@Test
	void pdfEmbedsVietnameseTextAndTurnsWideTablesLandscape() throws Exception {
		ExportedFile file = exporter.export(document, ExportFormat.PDF, TODAY);

		assertThat(file.fileName()).endsWith(".pdf");
		assertThat(file.contentType()).isEqualTo("application/pdf");
		assertThat(new String(file.content(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
		PdfReader reader = new PdfReader(file.content());
		try {
			assertThat(reader.getNumberOfPages()).isEqualTo(2);
			String first = new PdfTextExtractor(reader).getTextFromPage(1);
			assertThat(first).contains("Báo cáo điểm đóng góp").contains("Nguyễn Văn An").doesNotContain("Ban");
			assertThat(new PdfTextExtractor(reader).getTextFromPage(2)).contains("Không có dữ liệu.");
			Rectangle portrait = reader.getPageSizeWithRotation(1);
			assertThat(portrait.getHeight()).isGreaterThan(portrait.getWidth());
		}
		finally {
			reader.close();
		}
		ExportDocument wide = new ExportDocument("Rộng", null, "rong", List.of(new ExportSheet("Bảng",
			List.of("A", "B", "C", "D", "E", "F"), List.of(row("1", "2", "3", "4", "5", "6")))));
		PdfReader wideReader = new PdfReader(exporter.export(wide, ExportFormat.PDF, TODAY).content());
		try {
			Rectangle landscape = wideReader.getPageSizeWithRotation(1);
			assertThat(landscape.getWidth()).isGreaterThan(landscape.getHeight());
		}
		finally {
			wideReader.close();
		}
	}

	@Test
	void formatParsesOnlyKnownExtensions() {
		assertThat(ExportFormat.parse("xlsx")).contains(ExportFormat.XLSX);
		assertThat(ExportFormat.parse("pdf")).contains(ExportFormat.PDF);
		assertThat(ExportFormat.parse("PDF")).isEmpty();
		assertThat(ExportFormat.parse(null)).isEmpty();
	}

	@Test
	void dispositionKeepsAsciiFallbackAndUtf8Name() {
		assertThat(ExportResponses.dispositionOf("bao-cao-ok-2026-12-18.pdf"))
			.isEqualTo("attachment; filename=\"bao-cao-ok-2026-12-18.pdf\"; "
				+ "filename*=UTF-8''bao-cao-ok-2026-12-18.pdf");
		assertThat(ExportResponses.dispositionOf("Báo cáo \"x\".pdf"))
			.startsWith("attachment; filename=\"Bao cao x.pdf\"; filename*=UTF-8''B%C3%A1o%20c%C3%A1o");
		assertThat(ExportResponses.dispositionOf("a*b.pdf")).endsWith("filename*=UTF-8''a%2Ab.pdf");
	}

	private static List<Object> row(Object... cells) {
		return new ArrayList<>(Arrays.asList(cells));
	}

	private static List<String> texts(Row row) {
		List<String> texts = new ArrayList<>();
		row.forEach(cell -> texts.add(cell.getStringCellValue()));
		return texts;
	}

}
