package com.clubee.server.common.export;

public record ExportedFile(byte[] content, String fileName, String contentType) {
}
