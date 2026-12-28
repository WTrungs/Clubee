package com.clubee.server.modules.recruitment.repository;

import com.clubee.server.modules.recruitment.entity.ApplicationStatus;
import java.util.UUID;

public record ApplicationCount(UUID recruitmentId, ApplicationStatus status, long total) {
}
