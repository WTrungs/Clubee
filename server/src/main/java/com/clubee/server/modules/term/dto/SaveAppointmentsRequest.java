package com.clubee.server.modules.term.dto;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.fasterxml.jackson.annotation.JsonCreator;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

public record SaveAppointmentsRequest(List<Row> appointments, Long version) {
    public record Row(String role, UUID departmentId, UUID userId) {
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static SaveAppointmentsRequest fromJson(JsonNode body) {
        if (!body.isObject()) throw new BusinessException(ErrorCode.VALIDATION);
        var rows = body.path("appointments");
        if (!rows.isArray() || rows.size() > 60) throw new BusinessException(ErrorCode.VALIDATION)
            .withFieldError("appointments", "validation.handover.appointments");
        var result = new ArrayList<Row>();
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            if (!row.isObject()) throw new BusinessException(ErrorCode.VALIDATION)
                .withFieldError("appointments[" + i + "]", "validation.handover.appointment");
            result.add(new Row(row.path("role").isString() ? row.path("role").stringValue() : null,
                uuid(row.path("departmentId"), "appointments[" + i + "].departmentId"),
                uuid(row.path("userId"), "appointments[" + i + "].userId")));
        }
        var version = body.path("version");
        return new SaveAppointmentsRequest(result,
            version.isIntegralNumber() && version.canConvertToLong() ? version.longValue() : null);
    }

    private static UUID uuid(JsonNode node, String field) {
        if (node.isMissingNode() || node.isNull()) return null;
        try {
            if (node.isString()) return UUID.fromString(node.stringValue());
        } catch (IllegalArgumentException ignored) {
        }
        throw new BusinessException(ErrorCode.VALIDATION).withFieldError(field, "validation.handover.appointment");
    }
}
