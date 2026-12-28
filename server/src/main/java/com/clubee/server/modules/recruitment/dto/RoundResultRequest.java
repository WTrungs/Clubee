package com.clubee.server.modules.recruitment.dto;

import java.math.BigDecimal;

public record RoundResultRequest(String result, BigDecimal score, String note, Long version) {
}
