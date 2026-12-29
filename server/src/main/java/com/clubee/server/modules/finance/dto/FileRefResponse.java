package com.clubee.server.modules.finance.dto;

import java.util.UUID;

public record FileRefResponse(UUID id, String name, long size, String contentType) {
}
