package com.clubee.server.modules.event.repository;

import com.clubee.server.modules.event.entity.EventRegistrationStatus;

public record RegistrationStatusCount(EventRegistrationStatus status, long total, long guests) {
}
