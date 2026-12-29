package com.clubee.server.modules.finance.repository;

import com.clubee.server.modules.finance.entity.FundKind;

public record FundKindBalance(FundKind kind, Long balance) {
}
