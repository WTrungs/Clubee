package com.clubee.server.modules.recruitment.dto;

import java.util.UUID;

public record ApplicationAnswer(UUID questionId, String question, String text) {
}
