package com.clubee.server.modules.recruitment.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record RecruitmentRequest(
    @Size(min = 3, max = 120, message = "{validation.recruitment.field}") String name, @Size(max = 2000, message = "{validation.recruitment.field}") String description,
    Instant opensAt, Instant closesAt,
    @Size(min = 1, max = 100, message = "{validation.recruitment.field}") List<@NotNull(message = "{validation.recruitment.field}") @Valid Quota> quotas,
    @Size(min = 1, max = 5, message = "{validation.recruitment.field}") List<@NotNull(message = "{validation.recruitment.field}") @Valid Round> rounds,
    @Size(max = 20, message = "{validation.recruitment.field}") List<@NotNull(message = "{validation.recruitment.field}") @Valid Question> questions,
    @Size(max = 20, message = "{validation.recruitment.field}") List<@NotNull(message = "{validation.recruitment.field}") UUID> judgeIds,
    @Size(max = 10, message = "{validation.recruitment.field}") List<@NotNull(message = "{validation.recruitment.field}") @Valid Criterion> criteria, Long version) {
    public RecruitmentRequest {
        name = name == null ? null : name.trim();
        description = description == null ? null : description.trim();
    }
    public record Quota(@NotNull(message = "{validation.recruitment.field}") UUID departmentId, @NotNull(message = "{validation.recruitment.field}") @Min(value = 1, message = "{validation.recruitment.field}") @Max(value = 500, message = "{validation.recruitment.field}") Integer quota) {
    }
    public record Round(UUID id, @NotBlank(message = "{validation.recruitment.field}") @Size(min = 2, max = 80, message = "{validation.recruitment.field}") String name) {
        public Round { name = name == null ? null : name.trim(); }
    }
    public record Question(UUID id, @NotBlank(message = "{validation.recruitment.field}") @Size(min = 3, max = 300, message = "{validation.recruitment.field}") String text, @NotNull(message = "{validation.recruitment.field}") Boolean required) {
        public Question { text = text == null ? null : text.trim(); }
    }
    public record Criterion(UUID id, @NotBlank(message = "{validation.recruitment.field}") @Size(min = 2, max = 80, message = "{validation.recruitment.field}") String name, @NotNull(message = "{validation.recruitment.field}") @Min(value = 1, message = "{validation.recruitment.field}") @Max(value = 100, message = "{validation.recruitment.field}") Integer maxScore) {
        public Criterion { name = name == null ? null : name.trim(); }
    }
}
