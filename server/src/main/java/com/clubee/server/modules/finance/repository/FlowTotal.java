package com.clubee.server.modules.finance.repository;

import com.clubee.server.modules.finance.entity.Flow;

public record FlowTotal(Flow direction, Long amount) {
}
