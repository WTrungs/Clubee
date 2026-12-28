package com.clubee.server.modules.recruitment.service;

import java.math.BigDecimal;
import java.util.OptionalInt;

final class WholeNumbers {
    private WholeNumbers() {
    }

    static OptionalInt within(BigDecimal value, int min, int max) {
        if (value == null || value.compareTo(BigDecimal.valueOf(min)) < 0 || value.compareTo(BigDecimal.valueOf(max)) > 0) return OptionalInt.empty();
        return value.stripTrailingZeros().scale() <= 0 ? OptionalInt.of(value.intValue()) : OptionalInt.empty();
    }
}
