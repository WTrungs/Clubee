package com.clubee.server.modules.roster.dto;

public record MyMembershipTransitionRequest(@jakarta.validation.constraints.NotBlank(message = "{validation.member.action}") String action, String reason, @jakarta.validation.constraints.NotNull(message = "{validation.member.version}") @jakarta.validation.constraints.PositiveOrZero(message = "{validation.member.version}") Long version) {
}
