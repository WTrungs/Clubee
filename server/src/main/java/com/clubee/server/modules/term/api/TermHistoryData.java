package com.clubee.server.modules.term.api;

import com.clubee.server.modules.account.api.PersonName;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record TermHistoryData(Summary term, List<Holder> board, List<Department> departments, Fund generalFund,
    List<Entry> ledger, Instant capturedAt) {
    public record Summary(UUID id, String name, LocalDate startOn, LocalDate endOn, TermStatus status) {}
    public record Holder(UUID id, String role, String roleName, PersonName person, LocalDate startOn,
        LocalDate endOn, boolean revoked) {}
    public record Department(UUID id, String name, List<Holder> holders) {}
    public record Fund(UUID fundId, long openingBalance, long income, long expense, long closingBalance) {}
    public record Entry(UUID id, UUID fundId, String fundName, String type, String flow, long amount,
        String category, String description, LocalDate occurredOn, String status, PersonName proposer,
        UUID originalId, Instant createdAt, boolean actionRequired) {}
    public record Overview(Summary term, List<Holder> board, List<Department> departments, Fund generalFund,
        Instant capturedAt) {}
}
