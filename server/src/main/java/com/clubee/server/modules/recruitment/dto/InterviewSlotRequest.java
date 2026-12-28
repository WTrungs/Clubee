package com.clubee.server.modules.recruitment.dto;

import java.math.BigDecimal;
import java.util.List;

public record InterviewSlotRequest(String roundId, String startsAt, String endsAt, String location, BigDecimal capacity, List<String> judgeIds,
        Long version) {
}
