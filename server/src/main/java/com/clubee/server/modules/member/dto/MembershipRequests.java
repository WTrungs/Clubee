package com.clubee.server.modules.member.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public final class MembershipRequests {
    private MembershipRequests() {}

    public record Reason(@NotBlank(message = "{validation.member.reason}") String reason) {
        public Reason { reason = reason == null ? null : reason.strip(); }
    }
    public record Version(@NotNull(message = "{validation.member.version}") @PositiveOrZero(message = "{validation.member.version}") Long version) {}
    public record Transition(@NotBlank(message = "{validation.member.action}") String action,
            @NotNull(message = "{validation.member.version}") @PositiveOrZero(message = "{validation.member.version}") Long version, String reason) {
        public Transition { reason = reason == null ? null : reason.strip(); }
    }
    public record Decision(@NotBlank(message = "{validation.member.action}") String action,
            @NotNull(message = "{validation.member.version}") @PositiveOrZero(message = "{validation.member.version}") Long version, String note) {
        public Decision { note = note == null ? null : note.strip(); }
    }
}
