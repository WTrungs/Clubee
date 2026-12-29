package com.clubee.server.modules.finance.api;

import java.util.UUID;

public record EventFundState(UUID fundId, String status, boolean settled, long openAdvances) {
}
