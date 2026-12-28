package com.clubee.server.modules.recruitment.entity;

import java.util.UUID;

public record SavedAnswer(UUID questionId, String text) {
}
