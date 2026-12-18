package com.clubee.server.modules.file.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ImageMetadataStripperTest {

	private static final String SECRET = "vi-tri-chup-anh";

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void jpegLosesMetadataAndTrailingDataButStaysReadable(boolean progressive) throws IOException {
		byte[] clean = jpeg(progressive);
		byte[] dirty = join(
			Arrays.copyOf(clean, 2),
			segment(0xE1, join(ascii("Exif\0\0"), tiff(6), ascii(SECRET))),
			segment(0xE1, ascii("http://ns.adobe.com/xap/1.0/\0" + SECRET)),
			segment(0xFE, ascii(SECRET)),
			Arrays.copyOfRange(clean, 2, clean.length),
			ascii(SECRET));

		byte[] result = ImageMetadataStripper.strip("image/jpeg", dirty);

		assertThat(text(result)).doesNotContain(SECRET).contains(text(join(
			ascii("Exif\0\0MM\0*\0\0\0\10\0\1\1\22\0\3\0\0\0\1\0\6\0\0\0\0\0\0"))));
		BufferedImage image = ImageIO.read(new ByteArrayInputStream(result));
		assertThat(image.getWidth()).isEqualTo(32);
		assertThat(image.getHeight()).isEqualTo(16);
		assertThat(ImageMetadataStripper.strip("image/jpeg", result)).isEqualTo(result);
	}

	@Test
	void jpegWithNormalOrientationKeepsNoExifAtAll() throws IOException {
		byte[] clean = jpeg(false);
		byte[] dirty = join(Arrays.copyOf(clean, 2), segment(0xE1, join(ascii("Exif\0\0"), tiff(1))),
			Arrays.copyOfRange(clean, 2, clean.length));

		assertThat(ImageMetadataStripper.strip("image/jpeg", dirty)).isEqualTo(clean);
	}

	@Test
	void pngLosesTextAndTrailingData() throws IOException {
		byte[] clean = png();
		int afterHeader = 8 + 25;
		byte[] dirty = join(
			Arrays.copyOf(clean, afterHeader),
			chunk("tEXt", ascii("Comment\0" + SECRET)),
			chunk("eXIf", ascii(SECRET)),
			Arrays.copyOfRange(clean, afterHeader, clean.length),
			ascii(SECRET));

		assertThat(ImageMetadataStripper.strip("image/png", dirty)).isEqualTo(clean);
	}

	@Test
	void jpegKeepsColourSegmentsButNoThumbnail() throws IOException {
		byte[] clean = jpeg(false);
		int afterJfif = 2 + 18;
		byte[] colour = join(segment(0xE2, ascii("ICC_PROFILE\0ho-so-mau")), segment(0xEE, ascii("Adobe-mau")));
		byte[] dirty = join(
			Arrays.copyOf(clean, 2),
			segment(0xE0, join(Arrays.copyOfRange(clean, 6, afterJfif - 2), new byte[] {1, 1}, ascii(SECRET))),
			colour,
			segment(0xEE, ascii(SECRET)),
			Arrays.copyOfRange(clean, afterJfif, clean.length));

		assertThat(ImageMetadataStripper.strip("image/jpeg", dirty))
			.isEqualTo(join(Arrays.copyOf(clean, afterJfif), colour, Arrays.copyOfRange(clean, afterJfif, clean.length)));
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 1, 0xFFFF})
	void jpegWithImpossibleSegmentLengthIsRejected(int length) {
		byte[] content = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xDB, (byte) (length >> 8), (byte) length, 0, 0};

		assertRejected("image/jpeg", content);
	}

	@ParameterizedTest
	@ValueSource(ints = {-1, Integer.MAX_VALUE})
	void pngWithImpossibleChunkLengthIsRejected(int length) throws IOException {
		byte[] content = png();
		ByteBuffer.wrap(content).putInt(8, length);

		assertRejected("image/png", content);
	}

	@ParameterizedTest
	@ValueSource(strings = {"image/jpeg", "image/png"})
	void truncatedImageIsRejected(String contentType) throws IOException {
		byte[] whole = contentType.equals("image/png") ? png() : jpeg(false);

		assertRejected(contentType, Arrays.copyOf(whole, whole.length - 5));
	}

	private static void assertRejected(String contentType, byte[] content) {
		assertThatThrownBy(() -> ImageMetadataStripper.strip(contentType, content))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.INVALID_FILE));
	}

	private static byte[] jpeg(boolean progressive) throws IOException {
		ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
		ImageWriteParam param = writer.getDefaultWriteParam();
		if (progressive) {
			param.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
		}
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ImageOutputStream output = ImageIO.createImageOutputStream(bytes)) {
			writer.setOutput(output);
			writer.write(null, new IIOImage(new BufferedImage(32, 16, BufferedImage.TYPE_INT_RGB), null, null), param);
		}
		finally {
			writer.dispose();
		}
		return bytes.toByteArray();
	}

	private static byte[] png() throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(32, 16, BufferedImage.TYPE_INT_RGB), "png", bytes);
		return bytes.toByteArray();
	}

	private static byte[] tiff(int orientation) {
		return ByteBuffer.allocate(26).order(ByteOrder.LITTLE_ENDIAN)
			.put((byte) 'I').put((byte) 'I').putShort((short) 42).putInt(8)
			.putShort((short) 1)
			.putShort((short) 0x0112).putShort((short) 3).putInt(1).putShort((short) orientation).putShort((short) 0)
			.putInt(0)
			.array();
	}

	private static byte[] segment(int marker, byte[] payload) {
		return ByteBuffer.allocate(payload.length + 4)
			.put((byte) 0xFF).put((byte) marker).putShort((short) (payload.length + 2)).put(payload)
			.array();
	}

	private static byte[] chunk(String type, byte[] data) {
		CRC32 crc = new CRC32();
		crc.update(ascii(type));
		crc.update(data);
		return ByteBuffer.allocate(data.length + 12)
			.putInt(data.length).put(ascii(type)).put(data).putInt((int) crc.getValue())
			.array();
	}

	private static byte[] join(byte[]... parts) {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		Arrays.stream(parts).forEach(bytes::writeBytes);
		return bytes.toByteArray();
	}

	private static byte[] ascii(String value) {
		return value.getBytes(StandardCharsets.US_ASCII);
	}

	private static String text(byte[] content) {
		return new String(content, StandardCharsets.ISO_8859_1);
	}

}
