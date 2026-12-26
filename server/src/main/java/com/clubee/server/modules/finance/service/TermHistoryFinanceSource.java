package com.clubee.server.modules.finance.service;

import com.clubee.server.modules.term.api.*;
import com.clubee.server.modules.finance.repository.*;
import com.clubee.server.modules.finance.entity.*;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class TermHistoryFinanceSource implements TermHistorySource {
    private final tools.jackson.databind.json.JsonMapper json;
    private final FundRepository funds;
    private final FinanceTransactionRepository transactions;
    private final AccountDirectory accounts;

    @Override
    @Transactional(readOnly = true)
    public Contribution capture(TermView term) {
        var result = new LinkedHashMap<String, Object>();
        var fund = funds.findByClubIdAndKind(term.clubId(), FundKind.GENERAL);
        var rows = new ArrayList<Map<String, Object>>();
        long opening = 0, income = 0, expense = 0;
        if (fund.isPresent()) {
            var id = fund.get().getId();
            var posted = transactions.findByClubId(term.clubId()).stream().filter(row -> row.isPosted()
                && (id.equals(row.getFundId()) || id.equals(row.getTargetFundId()))).sorted(Comparator.comparing(FinanceTransaction::getOccurredOn).reversed().thenComparing(FinanceTransaction::getId)).toList();
            var people = accounts.namesOf(posted.stream().map(FinanceTransaction::getProposerId).distinct().toList());
            for (var tx : posted) {
                var flow = tx.flowFor(id);
                if (tx.getOccurredOn().isBefore(term.startOn())) { opening += flow == Flow.IN ? tx.getAmount() : -tx.getAmount(); continue; }
                if (tx.getOccurredOn().isAfter(term.endOn())) continue;
                if (flow == Flow.IN) income += tx.getAmount(); else expense += tx.getAmount();
                var row = new LinkedHashMap<String, Object>();
                row.put("id", tx.getId()); row.put("fundId", id); row.put("fundName", "Quỹ chung"); row.put("type", tx.getType()); row.put("flow", flow);
                row.put("amount", tx.getAmount()); row.put("category", tx.getCategory()); row.put("description", tx.getDescription()); row.put("occurredOn", tx.getOccurredOn());
                row.put("status", tx.getStatus()); row.put("proposer", people.getOrDefault(tx.getProposerId(), new PersonName(tx.getProposerId(), "Không xác định tên tại thời điểm ghi nhận")));
                row.put("originalId", tx.getOriginalId()); row.put("createdAt", tx.getCreatedAt()); row.put("actionRequired", false); rows.add(row);
            }
            result.put("generalFund", Map.of("fundId", id, "openingBalance", opening, "income", income, "expense", expense, "closingBalance", opening + income - expense));
        } else result.put("generalFund", null);
        result.put("ledger", rows);
        return json.convertValue(result, Contribution.class);
    }
}
