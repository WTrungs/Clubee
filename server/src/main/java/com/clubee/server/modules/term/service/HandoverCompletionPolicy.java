package com.clubee.server.modules.term.service;

import com.clubee.server.modules.term.api.*;
import com.clubee.server.modules.term.dto.HandoverCompletionPreview;
import com.clubee.server.modules.term.entity.Handover;
import com.clubee.server.modules.term.entity.HandoverItem;
import java.time.Clock;
import java.time.LocalDate;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class HandoverCompletionPolicy {
    private final HandoverService service;
    private final TermPreparationService preparation;
    private final ObjectProvider<HandoverCompletionContext> context;
    private final HandoverConfirmationPolicy confirmations;
    private final Clock clock;

    public record Evaluation(List<String> blockers, HandoverCompletionPreview preview,
        List<HandoverCompletionContext.Department> plan, List<HandoverCompletionContext.Appointment> appointments) {}

    public Evaluation evaluate(Handover handover, List<HandoverItem> items, UUID viewer) {
        if (!"OPEN".equals(handover.getStatus())) return new Evaluation(List.of(), null, List.of(), List.of());
        var from = service.term(handover.getClubId(), handover.getFromTermId());
        var to = service.term(handover.getClubId(), handover.getToTermId());
        var management = service.response(handover, viewer);
        var blockers = new ArrayList<String>();
        var today = LocalDate.now(clock);
        if (from.getStatus() != TermStatus.HANDING_OVER || to.getStatus() != TermStatus.PREPARING) blockers.add("Trạng thái hai nhiệm kỳ không phù hợp để hoàn tất bàn giao.");
        if (!today.minusDays(1).isAfter(from.getStartOn())) blockers.add("Ngày kết thúc nhiệm kỳ cũ (hôm qua) phải sau ngày bắt đầu nhiệm kỳ cũ.");
        if (!to.getEndOn().isAfter(today)) blockers.add("Ngày kết thúc nhiệm kỳ mới phải sau hôm nay; sửa ở trang Nhiệm kỳ.");
        if (management.appointments().stream().noneMatch(row -> row.role().equals("PRESIDENT") && row.eligible())) blockers.add("Chưa có Chủ nhiệm đủ điều kiện cho nhiệm kỳ mới.");
        management.appointments().stream().filter(row -> !row.eligible()).forEach(row -> blockers.add(row.person().fullName() + ": " + row.ineligibleReason()));
        long pending = items.stream().filter(item -> "PENDING".equals(item.getStatus())).count();
        if (pending > 0) blockers.add("Còn " + pending + " mục bàn giao chờ xác nhận.");
        for (var item : items) {
            if (!"CONFIRMED".equals(item.getStatus()) || !HandoverConfirmationPolicy.needsDecision(item)) continue;
            var decision = item.getConfirmation() == null ? null : item.getConfirmation().eventLead();
            var current = item.getPayload().event().lead();
            if (decision == null || !confirmations.eligibleLead(handover.getClubId(), decision.person().id())
                || !List.of("KEEP", "REPLACE").contains(decision.action())
                || "KEEP".equals(decision.action()) && (current == null || !current.id().equals(decision.person().id()))) {
                blockers.add(item.getTitle() + ": cần xác nhận lại quyết định Trưởng BTC.");
            }
        }
        var resolved = preparation.plan(to);
        var names = new HashSet<String>();
        for (var entry : resolved) {
            if (entry.dropped() && entry.dropBlockedReason() != null) blockers.add(entry.dropBlockedReason());
            if (!entry.dropped() && !names.add(entry.name().trim().toLowerCase(Locale.ROOT))) blockers.add("Kế hoạch ban trùng tên: " + entry.name() + ".");
        }
        var plan = resolved.stream().map(row -> new HandoverCompletionContext.Department(row.departmentId(), row.name(), row.description(), row.dropped())).toList();
        var appointments = handover.getAppointments().stream().map(row -> new HandoverCompletionContext.Appointment(row.role(), row.departmentId(), row.userId())).toList();
        var replacements = items.stream().filter(item -> "CONFIRMED".equals(item.getStatus()) && item.getConfirmation() != null
            && item.getConfirmation().eventLead() != null && "REPLACE".equals(item.getConfirmation().eventLead().action())).toList();
        var inspection = context.getObject().inspect(HandoverService.view(from), appointments, !replacements.isEmpty());
        blockers.addAll(inspection.blockers());
        var preview = new HandoverCompletionPreview(inspection.endingPositionCount(), appointments.size(),
            resolved.stream().filter(row -> row.dropped()).map(row -> row.name()).toList(),
            resolved.stream().filter(row -> row.departmentId() == null && !row.dropped()).map(row -> row.name()).toList(),
            resolved.stream().filter(row -> !row.dropped() && row.currentName() != null && !row.currentName().equals(row.name()))
                .map(row -> new HandoverCompletionPreview.RenamedDepartment(row.currentName(), row.name())).toList(),
            replacements.stream().map(item -> new HandoverCompletionPreview.LeadReplacement(item.getTitle(), item.getPayload().event().lead(), item.getConfirmation().eventLead().person())).toList(),
            today.minusDays(1), today);
        return new Evaluation(List.copyOf(blockers), preview, plan, appointments);
    }
}
