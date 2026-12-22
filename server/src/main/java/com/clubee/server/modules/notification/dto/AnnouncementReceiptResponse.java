package com.clubee.server.modules.notification.dto;

import java.time.Instant;

public record AnnouncementReceiptResponse(PersonRefResponse person, Instant readAt) {
}
