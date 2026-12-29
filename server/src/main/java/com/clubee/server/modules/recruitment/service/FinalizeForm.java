package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.exception.FieldErrorDetail;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.recruitment.dto.FinalizeRequest;
import com.clubee.server.modules.recruitment.dto.RecruitmentRequest;
import com.clubee.server.modules.recruitment.entity.FinalDecision;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

record FinalizeForm(List<Row> rows, Integer responseDays, List<UUID> overQuota, List<FieldErrorDetail> errors) {
    static final int DAYS_MIN = 1;
    static final int DAYS_MAX = 30;

    record Row(ApplicationProgress progress, FinalDecision decision, UUID departmentId, Integer reserveOrder) {
    }

    static FinalizeForm parse(List<RecruitmentRequest.Quota> quotas, List<ApplicationProgress> applications, FinalizeRequest request) {
        var reader = new Reader(applications.stream().collect(Collectors.toMap(progress -> progress.application().getId(), Function.identity())),
            quotas.stream().map(RecruitmentRequest.Quota::departmentId).collect(Collectors.toSet()));
        var sent = request.decisions() == null ? List.<FinalizeRequest.Decision>of() : request.decisions();
        for (int index = 0; index < sent.size(); index++) reader.read("decisions[" + index + "].", sent.get(index));
        if (!reader.seen.containsAll(reader.own.keySet())) reader.errors.add(new FieldErrorDetail("decisions", "Cần quyết định cho mọi đơn chưa rút."));
        var days = WholeNumbers.within(request.responseDays(), DAYS_MIN, DAYS_MAX);
        if (days.isEmpty()) reader.errors.add(new FieldErrorDetail("responseDays", "Số ngày nhận kết quả từ " + DAYS_MIN + " đến " + DAYS_MAX + "."));
        var over = quotas.stream().filter(quota -> reader.admitted.getOrDefault(quota.departmentId(), 0) > quota.quota())
            .map(RecruitmentRequest.Quota::departmentId).toList();
        return new FinalizeForm(List.copyOf(reader.rows), days.isPresent() ? days.getAsInt() : null, over, List.copyOf(reader.errors));
    }

    private static final class Reader {
        private final Map<UUID, ApplicationProgress> own;
        private final Set<UUID> open;
        private final Set<UUID> seen = new HashSet<>();
        private final Map<UUID, Integer> admitted = new HashMap<>();
        private final Map<UUID, Set<Integer>> orders = new HashMap<>();
        private final Set<FieldErrorDetail> errors = new LinkedHashSet<>();
        private final List<Row> rows = new ArrayList<>();

        private Reader(Map<UUID, ApplicationProgress> own, Set<UUID> open) {
            this.own = own;
            this.open = open;
        }

        private void read(String at, FinalizeRequest.Decision sent) {
            var progress = sent == null ? null : QueryParams.uuid(sent.applicationId()).map(own::get).orElse(null);
            if (progress == null || !seen.add(progress.application().getId())) {
                errors.add(new FieldErrorDetail(at + "applicationId", "Đơn không thuộc đợt này hoặc bị lặp."));
                return;
            }
            var decision = Arrays.stream(FinalDecision.values()).filter(value -> value.name().equals(sent.decision())).findFirst().orElse(null);
            if (decision == null) {
                errors.add(new FieldErrorDetail(at + "decision", "Chọn Trúng tuyển, Dự bị hoặc Trượt."));
                return;
            }
            if (decision == FinalDecision.NOT_ADMITTED) {
                rows.add(new Row(progress, decision, null, null));
                return;
            }
            if (!progress.passedAll()) {
                errors.add(new FieldErrorDetail(at + "decision", "Đơn chưa đạt mọi vòng nên chỉ có thể Trượt."));
                return;
            }
            var department = QueryParams.uuid(sent.departmentId()).filter(progress.application()::chose).orElse(null);
            if (department == null) {
                errors.add(new FieldErrorDetail(at + "departmentId", "Ban phải nằm trong nguyện vọng của ứng viên."));
                return;
            }
            if (!open.contains(department)) {
                errors.add(new FieldErrorDetail(at + "departmentId", "Ban này không còn chỉ tiêu trong đợt."));
                return;
            }
            if (decision == FinalDecision.ADMITTED) {
                admitted.merge(department, 1, Integer::sum);
                rows.add(new Row(progress, decision, department, null));
                return;
            }
            var order = WholeNumbers.within(sent.reserveOrder(), 1, Integer.MAX_VALUE);
            if (order.isEmpty()) errors.add(new FieldErrorDetail(at + "reserveOrder", "Thứ tự dự bị là số nguyên từ 1."));
            else if (!orders.computeIfAbsent(department, key -> new HashSet<>()).add(order.getAsInt())) {
                errors.add(new FieldErrorDetail(at + "reserveOrder", "Thứ tự dự bị bị trùng trong ban."));
            } else rows.add(new Row(progress, decision, department, order.getAsInt()));
        }
    }
}
