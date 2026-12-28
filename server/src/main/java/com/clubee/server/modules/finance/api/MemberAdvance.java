package com.clubee.server.modules.finance.api;

import java.util.UUID;

public record MemberAdvance(UUID id, String purpose, long amount) {
}
