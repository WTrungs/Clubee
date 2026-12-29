package com.clubee.server.modules.file.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.OptionalInt;
import java.util.Set;

final class ImageMetadataStripper {

	private static final int SOI = 0xD8;

	private static final int EOI = 0xD9;

	private static final int SOS = 0xDA;

	private static final int APP0 = 0xE0;

	private static final int APP1 = 0xE1;

	private static final int APP2 = 0xE2;

	private static final int APP14 = 0xEE;

	private static final int APP15 = 0xEF;

	private static final int COMMENT = 0xFE;

	private static final int ORIENTATION_TAG = 0x0112;

	private static final int JFIF_SEGMENT_LENGTH = 18;

	private static final int PNG_SIGNATURE_LENGTH = 8;

	private static final Set<String> PNG_METADATA_CHUNKS = Set.of("eXIf", "tEXt", "zTXt", "iTXt", "tIME");

	private ImageMetadataStripper() {
	}

	static byte[] strip(String contentType, byte[] content) {
		return switch (contentType) {
			case "image/jpeg" -> stripJpeg(content);
			case "image/png" -> stripPng(content);
			default -> content;
		};
	}

	private static byte[] stripJpeg(byte[] content) {
		require(content.length >= 4 && unsigned(content, 0) == 0xFF && unsigned(content, 1) == SOI);
		ByteArrayOutputStream body = new ByteArrayOutputStream(content.length);
		byte[] header = new byte[0];
		OptionalInt orientation = OptionalInt.empty();
		int position = 2;
		while (true) {
			require(position + 1 < content.length && unsigned(content, position) == 0xFF);
			while (position + 1 < content.length && unsigned(content, position + 1) == 0xFF) {
				position++;
			}
			require(position + 1 < content.length);
			int marker = unsigned(content, position + 1);
			if (marker == EOI) {
				body.write(content, position, 2);
				break;
			}
			require(position + 3 < content.length);
			int end = position + 2 + ((unsigned(content, position + 2) << 8) | unsigned(content, position + 3));
			require(end >= position + 4 && end <= content.length);
			if (marker == APP0 && startsWith(content, position + 4, end, "JFIF\0")) {
				header = withoutThumbnail(content, position, end);
			}
			else if (marker == APP1 && startsWith(content, position + 4, end, "Exif\0\0")) {
				OptionalInt found = orientationOf(Arrays.copyOfRange(content, position + 10, end));
				orientation = found.isPresent() ? found : orientation;
			}
			else if (keeps(marker, content, position + 4, end)) {
				body.write(content, position, end - position);
			}
			position = end;
			if (marker == SOS) {
				int next = nextMarker(content, position);
				body.write(content, position, next - position);
				position = next;
			}
		}
		ByteArrayOutputStream result = new ByteArrayOutputStream(content.length);
		result.write(0xFF);
		result.write(SOI);
		result.writeBytes(header);
		orientation.ifPresent(value -> result.writeBytes(orientationSegment(value)));
		result.writeBytes(body.toByteArray());
		return result.toByteArray();
	}

	private static byte[] withoutThumbnail(byte[] content, int from, int to) {
		require(to - from >= JFIF_SEGMENT_LENGTH);
		byte[] segment = Arrays.copyOfRange(content, from, from + JFIF_SEGMENT_LENGTH);
		segment[2] = 0;
		segment[3] = JFIF_SEGMENT_LENGTH - 2;
		segment[16] = 0;
		segment[17] = 0;
		return segment;
	}

	private static boolean keeps(int marker, byte[] content, int from, int to) {
		if (marker == APP2) {
			return startsWith(content, from, to, "ICC_PROFILE\0");
		}
		if (marker == APP14) {
			return startsWith(content, from, to, "Adobe");
		}
		return marker != COMMENT && (marker < APP0 || marker > APP15);
	}

	private static int nextMarker(byte[] content, int from) {
		for (int index = from; index + 1 < content.length; index++) {
			if (unsigned(content, index) == 0xFF) {
				int next = unsigned(content, index + 1);
				if (next != 0x00 && next != 0xFF && (next < 0xD0 || next > 0xD7)) {
					return index;
				}
			}
		}
		throw corrupt();
	}

	private static OptionalInt orientationOf(byte[] tiff) {
		if (tiff.length < 8) {
			return OptionalInt.empty();
		}
		ByteBuffer buffer = ByteBuffer.wrap(tiff).order(tiff[0] == 'I' ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
		long directory = Integer.toUnsignedLong(buffer.getInt(4));
		if (directory + 2 > tiff.length) {
			return OptionalInt.empty();
		}
		int count = Short.toUnsignedInt(buffer.getShort((int) directory));
		for (int index = 0; index < count; index++) {
			int entry = (int) directory + 2 + index * 12;
			if (entry + 12 > tiff.length) {
				break;
			}
			if (Short.toUnsignedInt(buffer.getShort(entry)) == ORIENTATION_TAG) {
				int value = Short.toUnsignedInt(buffer.getShort(entry + 8));
				return value >= 2 && value <= 8 ? OptionalInt.of(value) : OptionalInt.empty();
			}
		}
		return OptionalInt.empty();
	}

	private static byte[] orientationSegment(int orientation) {
		return ByteBuffer.allocate(36)
			.put((byte) 0xFF).put((byte) APP1).putShort((short) 34)
			.put("Exif\0\0".getBytes(StandardCharsets.US_ASCII))
			.put((byte) 'M').put((byte) 'M').putShort((short) 42).putInt(8)
			.putShort((short) 1)
			.putShort((short) ORIENTATION_TAG).putShort((short) 3).putInt(1).putShort((short) orientation).putShort((short) 0)
			.putInt(0)
			.array();
	}

	private static byte[] stripPng(byte[] content) {
		require(content.length > PNG_SIGNATURE_LENGTH);
		ByteArrayOutputStream result = new ByteArrayOutputStream(content.length);
		result.write(content, 0, PNG_SIGNATURE_LENGTH);
		int position = PNG_SIGNATURE_LENGTH;
		String type = "";
		while (!type.equals("IEND")) {
			require(position + 12 <= content.length);
			int length = ByteBuffer.wrap(content, position, 4).getInt();
			require(length >= 0 && length <= content.length - position - 12);
			type = new String(content, position + 4, 4, StandardCharsets.US_ASCII);
			require(position != PNG_SIGNATURE_LENGTH || type.equals("IHDR"));
			if (!PNG_METADATA_CHUNKS.contains(type)) {
				result.write(content, position, length + 12);
			}
			position += length + 12;
		}
		return result.toByteArray();
	}

	private static boolean startsWith(byte[] content, int from, int to, String prefix) {
		byte[] expected = prefix.getBytes(StandardCharsets.US_ASCII);
		return to - from >= expected.length
			&& Arrays.equals(content, from, from + expected.length, expected, 0, expected.length);
	}

	private static int unsigned(byte[] content, int index) {
		return content[index] & 0xFF;
	}

	private static void require(boolean valid) {
		if (!valid) {
			throw corrupt();
		}
	}

	private static BusinessException corrupt() {
		return new BusinessException(ErrorCode.INVALID_FILE).withDetail("error.file.imageCorrupt");
	}

}
