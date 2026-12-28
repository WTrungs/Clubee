package com.clubee.server.modules.recruitment.repository;

import java.util.UUID;

public record ExpiredAdmission(UUID clubId, UUID applicationId) {
}
