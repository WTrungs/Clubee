package com.clubee.server.modules.recruitment.dto;

import java.math.BigDecimal;
import java.util.List;

public record FinalizeRequest(List<Decision> decisions, BigDecimal responseDays, Long version) {
    public record Decision(String applicationId, String decision, String departmentId, BigDecimal reserveOrder) {
    }
}
