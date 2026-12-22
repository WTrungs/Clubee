package com.clubee.server.modules.task.dto;

import java.util.UUID;

public record TaskLinkResponse(UUID id, String title, String status) {

}
