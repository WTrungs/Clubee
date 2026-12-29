package com.clubee.server.modules.term.api;

import java.util.List;

public interface TermHistorySource {
    Contribution capture(TermView term);
    record Contribution(List<TermHistoryData.Holder> board, List<TermHistoryData.Department> departments,
        TermHistoryData.Fund generalFund, List<TermHistoryData.Entry> ledger) {}
}
