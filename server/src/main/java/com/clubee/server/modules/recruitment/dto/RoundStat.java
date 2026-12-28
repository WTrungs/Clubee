package com.clubee.server.modules.recruitment.dto;

import java.util.UUID;

public record RoundStat(UUID roundId, long pending, long passed, long failed) {
}
