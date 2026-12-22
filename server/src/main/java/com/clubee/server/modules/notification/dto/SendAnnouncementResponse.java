package com.clubee.server.modules.notification.dto;

import java.util.UUID;

public record SendAnnouncementResponse(UUID id, long recipientCount) {
}
