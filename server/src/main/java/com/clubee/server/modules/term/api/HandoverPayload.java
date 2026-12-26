package com.clubee.server.modules.term.api;

import com.clubee.server.modules.account.api.PersonName;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record HandoverPayload(FundInfo fund, AdvanceInfo advance, EventInfo event, TaskInfo task,
    DocumentsInfo documents, AssetsInfo assets) {
    public record FundInfo(String fundKind, long balance, long pendingCount, String eventName) {
    }
    public record AdvanceInfo(String fundName, PersonName requester, long amount, String status,
        long outstanding, LocalDate settleBy, boolean overdue) {
    }
    public record EventInfo(String status, Instant startAt, Instant endAt, PersonName lead,
        int openTaskCount, boolean needsLeadDecision) {
    }
    public record TaskInfo(String scopeType, String scopeName, PersonName owner, PersonName assigner,
        String status, Instant dueAt, boolean overdue) {
    }
    public record DocumentsInfo(String termName, int count) {
    }
    public record Quantities(int good, int damaged, int lost, int disposed) {
    }
    public record LoanInfo(UUID loanId, String assetName, PersonName borrower, int quantity,
        LocalDate dueOn, boolean overdue) {
    }
    public record AssetsInfo(int assetCount, Quantities quantities, List<LoanInfo> onLoan) {
        public AssetsInfo { onLoan = List.copyOf(onLoan); }
    }
}
