package com.clubee.server.modules.finance.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.finance.entity.*;
import com.clubee.server.modules.finance.repository.*;
import com.clubee.server.modules.term.api.*;
import com.clubee.server.modules.term.api.HandoverPayload.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class HandoverFinanceSource implements HandoverSourceProvider {
    private final FundRepository funds;
    private final AdvanceRepository advances;
    private final FinanceTransactionRepository transactions;
    private final ObjectProvider<HandoverEventContext> eventContext;
    private final AccountDirectory accounts;

    @Override
    public Set<HandoverItemKind> kinds() { return Set.of(HandoverItemKind.FUND, HandoverItemKind.ADVANCE); }

    @Override
    @Transactional(readOnly = true)
    public List<HandoverSource> load(TermView from, LocalDate today, Instant now) {
        var clubFunds = funds.findByClubId(from.clubId());
        var clubTransactions = transactions.findByClubId(from.clubId());
        var eventIds = clubFunds.stream().filter(fund -> !fund.isGeneral()).map(Fund::getEventId).collect(java.util.stream.Collectors.toSet());
        var events = eventContext.getObject().fundEvents(from.clubId(), eventIds);
        var names = new HashMap<UUID, String>();
        for (var fund : clubFunds) {
            var event = fund.isGeneral() ? null : events.get(fund.getEventId());
            if (!fund.isGeneral() && event == null) throw new BusinessException(ErrorCode.HANDOVER_DATA_INCONSISTENT);
            names.put(fund.getId(), fund.isGeneral() ? "Quỹ chung" : "Quỹ " + event.name());
        }
        var result = new ArrayList<HandoverSource>();
        for (var fund : clubFunds) {
            if (!fund.isOpen()) continue;
            var totals = transactions.flowsOf(fund.getId());
            var event = fund.isGeneral() ? null : events.get(fund.getEventId());
            var payload = new HandoverPayload(new FundInfo(fund.getKind().name(), totals.income() - totals.expense(),
                totals.pendingCount(), event == null ? null : event.name()), null, null, null, null, null);
            var revisions = new ArrayList<HandoverSource.Revision>();
            revisions.add(new HandoverSource.Revision(fund.getId().toString(), fund.getVersion(), fund.getStatus().name()));
            clubTransactions.stream().filter(tx -> (tx.getStatus() == TransactionStatus.POSTED || TransactionStatus.PENDING.contains(tx.getStatus()))
                && (fund.getId().equals(tx.getFundId()) || fund.getId().equals(tx.getTargetFundId())))
                .forEach(tx -> revisions.add(new HandoverSource.Revision(tx.getId().toString(), tx.getVersion(), tx.getStatus().name())));
            result.add(new HandoverSource(HandoverItemKind.FUND, fund.getId(), names.get(fund.getId()), payload, revisions,
                fund.isGeneral() ? "0" : "1" + event.startAt()));
        }
        var open = advances.findByClubId(from.clubId()).stream()
            .filter(advance -> advance.getStatus() == AdvanceStatus.APPROVED || advance.isHeld()).toList();
        var people = open.isEmpty() ? Map.<UUID, PersonName>of()
            : accounts.namesOf(open.stream().map(Advance::getRequesterId).distinct().toList());
        for (var advance : open) {
            var name = names.get(advance.getFundId());
            if (name == null) throw new BusinessException(ErrorCode.HANDOVER_DATA_INCONSISTENT);
            var requester = people.getOrDefault(advance.getRequesterId(), new PersonName(advance.getRequesterId(), "Người dùng không còn tồn tại"));
            var payload = new HandoverPayload(null, new AdvanceInfo(name, requester, advance.getAmount(), advance.getStatus().name(),
                advance.isHeld() ? Math.max(0, advance.getAmount() - advance.getConfirmedAmount()) : advance.getAmount(),
                advance.getSettleBy(), advance.overdueOn(today)), null, null, null, null);
            result.add(new HandoverSource(HandoverItemKind.ADVANCE, advance.getId(), advance.getPurpose(), payload,
                List.of(new HandoverSource.Revision(advance.getId().toString(), advance.getVersion(), advance.getStatus().name())), advance.getSettleBy().toString()));
        }
        return result;
    }
}
