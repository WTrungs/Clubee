package com.clubee.server.modules.account.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record CompletePresidencyTransfer(@NotNull(message = "{validation.presidency.successor}") UUID accountId) { }
