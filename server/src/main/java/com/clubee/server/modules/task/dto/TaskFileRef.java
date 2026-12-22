package com.clubee.server.modules.task.dto;

import java.util.UUID;

public record TaskFileRef(UUID id, String name, long size, String contentType) {

}
