package com.clubee.server.modules.recruitment.service;

import static com.clubee.server.modules.recruitment.service.RecruitmentSamples.application;
import static com.clubee.server.modules.recruitment.service.RecruitmentSamples.failed;
import static com.clubee.server.modules.recruitment.service.RecruitmentSamples.passed;
import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.common.exception.FieldErrorDetail;
import com.clubee.server.modules.recruitment.dto.FinalizeRequest;
import com.clubee.server.modules.recruitment.dto.RecruitmentDepartment;
import com.clubee.server.modules.recruitment.dto.RecruitmentRequest;
import com.clubee.server.modules.recruitment.entity.FinalDecision;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;

class ResultRulesTest {
    private final UUID media = UUID.randomUUID();
    private final UUID music = UUID.randomUUID();
    private final UUID logistics = UUID.randomUUID();
    private final List<RecruitmentRequest.Quota> quotas = List.of(new RecruitmentRequest.Quota(media, 1), new RecruitmentRequest.Quota(music, 1),
        new RecruitmentRequest.Quota(logistics, 1));
    private final ApplicationProgress tu = passed(application(1, music, media), 82, 88);
    private final ApplicationProgress tam = passed(application(9, music), 90, 80);
    private final ApplicationProgress dat = passed(application(2, music, logistics), 70, 80);
    private final ApplicationProgress lan = passed(application(9, media, music), 60, 60);
    private final ApplicationProgress khanh = passed(application(9, music, logistics), 50, 50);
    private final ApplicationProgress yen = failed(application(9, media));
    private final List<ApplicationProgress> everyone = List.of(yen, khanh, lan, dat, tam, tu);

    @Test
    void ranksByScoreThenSubmissionAndFillsChoicesInOrder() {
        assertThat(ResultRules.blockersOf(everyone)).isEmpty();
        assertThat(ResultRules.propose(quotas, everyone)).extracting(ResultRules.Proposed::progress, ResultRules.Proposed::rank,
            ResultRules.Proposed::decision, ResultRules.Proposed::departmentId, ResultRules.Proposed::reserveOrder).containsExactly(
                Tuple.tuple(tu, 1, FinalDecision.ADMITTED, music, null), Tuple.tuple(tam, 2, FinalDecision.RESERVE, music, 1),
                Tuple.tuple(dat, 3, FinalDecision.ADMITTED, logistics, null), Tuple.tuple(lan, 4, FinalDecision.ADMITTED, media, null),
                Tuple.tuple(khanh, 5, FinalDecision.NOT_ADMITTED, null, null), Tuple.tuple(yen, null, FinalDecision.NOT_ADMITTED, null, null));
    }

    @Test
    void waitingApplicationsAreBlockers() {
        var waiting = passed(application(3, music), 70);
        assertThat(ResultRules.blockersOf(List.of(tu, waiting, passed(application(4, music))))).containsExactly("Còn 2 đơn chưa xét xong các vòng.");
        assertThat(ResultRules.propose(quotas, List.of(waiting)).getFirst().decision()).isEqualTo(FinalDecision.NOT_ADMITTED);
    }

    @Test
    void acceptsTheProposalAsItIs() {
        var form = parse(proposal(), "7");
        assertThat(form.errors()).isEmpty();
        assertThat(form.overQuota()).isEmpty();
        assertThat(form.rows()).hasSize(6);
        assertThat(form.responseDays()).isEqualTo(7);
        assertThat(FinalizeForm.parse(quotas, List.of(), new FinalizeRequest(null, BigDecimal.ONE, 0L)).errors()).isEmpty();
    }

    @Test
    void reportsQuotaSeparatelyFromRowErrors() {
        var rows = proposal();
        rows.set(1, row(tam, "ADMITTED", music, null));
        assertThat(parse(rows, "7").overQuota()).containsExactly(music);
        rows = proposal();
        rows.set(3, row(lan, "ADMITTED", logistics, null));
        assertThat(fields(parse(rows, "0"))).containsExactly("decisions[3].departmentId", "responseDays");
        assertThat(fields(parse(proposal(), "31"))).containsExactly("responseDays");
        assertThat(fields(parse(proposal(), "7.5"))).containsExactly("responseDays");
    }

    @Test
    void checksEveryRow() {
        var rows = proposal();
        rows.set(5, row(yen, "RESERVE", media, "1"));
        assertThat(fields(parse(rows, "7"))).containsExactly("decisions[5].decision");
        rows.set(5, row(yen, "MAYBE", null, null));
        assertThat(fields(parse(rows, "7"))).containsExactly("decisions[5].decision");
        assertThat(fields(parse(proposal().subList(1, 6), "7"))).containsExactly("decisions");
        rows = proposal();
        rows.add(rows.getFirst());
        rows.add(null);
        rows.add(row(passed(application(1, music), 1, 1), "NOT_ADMITTED", null, null));
        assertThat(fields(parse(rows, "7"))).containsExactly("decisions[6].applicationId", "decisions[7].applicationId", "decisions[8].applicationId");
    }

    @Test
    void departmentsWithoutQuotaCannotReceiveAnyone() {
        var remaining = List.of(new RecruitmentRequest.Quota(media, 1), new RecruitmentRequest.Quota(logistics, 1));
        for (var chosen : List.of(row(tam, "ADMITTED", music, null), row(tam, "RESERVE", music, "1"))) {
            var form = FinalizeForm.parse(remaining, List.of(tam), new FinalizeRequest(List.of(chosen), BigDecimal.ONE, 0L));
            assertThat(form.errors()).containsExactly(new FieldErrorDetail("decisions[0].departmentId", "Ban này không còn chỉ tiêu trong đợt."));
        }
        assertThat(ResultRules.propose(remaining, List.of(tam)).getFirst().decision()).isEqualTo(FinalDecision.NOT_ADMITTED);
    }

    @Test
    void reserveOrdersAreWholeAndUniqueWithinADepartment() {
        var rows = proposal();
        rows.set(4, row(khanh, "RESERVE", music, "1"));
        assertThat(parse(rows, "7").errors()).containsExactly(new FieldErrorDetail("decisions[4].reserveOrder", "Thứ tự dự bị bị trùng trong ban."));
        rows.set(4, row(khanh, "RESERVE", logistics, "1"));
        assertThat(parse(rows, "7").errors()).isEmpty();
        for (var order : new String[] {null, "0", "1.5"}) {
            rows.set(4, row(khanh, "RESERVE", music, order));
            assertThat(parse(rows, "7").errors()).containsExactly(new FieldErrorDetail("decisions[4].reserveOrder", "Thứ tự dự bị là số nguyên từ 1."));
        }
    }

    @Test
    void freeSeatsAreQuotaMinusWaitingAndAccepted() {
        var accepted = admitted();
        accepted.application().accept();
        var declined = admitted();
        declined.application().decline();
        var reserve = passed(application(4, music), 60, 60);
        reserve.application().reserve(music, "Chuyên môn", 1);
        var result = DepartmentResults.of(List.of(new RecruitmentDepartment(music, "Chuyên môn", 3), new RecruitmentDepartment(media, "Truyền thông", 1)),
            List.of(accepted.application(), declined.application(), reserve.application(), admitted().application())).getFirst();
        assertThat(result.pending()).isEqualTo(1);
        assertThat(result.accepted()).isEqualTo(1);
        assertThat(result.declined()).isEqualTo(1);
        assertThat(result.reserves()).isEqualTo(1);
        assertThat(result.freeSlots()).isEqualTo(1);
    }

    @Test
    void responseIsOpenUntilTheDeadline() {
        var row = admitted().application();
        assertThat(row.respondableAt(RecruitmentSamples.START)).isTrue();
        assertThat(row.respondableAt(RecruitmentSamples.START.plusMillis(1))).isFalse();
        row.decline();
        assertThat(row.respondableAt(RecruitmentSamples.START)).isFalse();
    }

    private ApplicationProgress admitted() {
        var progress = passed(application(5, music), 70, 70);
        progress.application().admit(music, "Chuyên môn", RecruitmentSamples.START);
        return progress;
    }

    private List<FinalizeRequest.Decision> proposal() {
        var rows = new ArrayList<FinalizeRequest.Decision>();
        ResultRules.propose(quotas, everyone).forEach(row -> rows.add(row(row.progress(), row.decision().name(), row.departmentId(),
            row.reserveOrder() == null ? null : row.reserveOrder().toString())));
        return rows;
    }

    private FinalizeForm parse(List<FinalizeRequest.Decision> rows, String days) {
        return FinalizeForm.parse(quotas, everyone, new FinalizeRequest(rows, new BigDecimal(days), 0L));
    }

    private static FinalizeRequest.Decision row(ApplicationProgress progress, String decision, UUID department, String order) {
        return new FinalizeRequest.Decision(progress.application().getId().toString(), decision, department == null ? null : department.toString(),
            order == null ? null : new BigDecimal(order));
    }

    private static List<String> fields(FinalizeForm form) {
        return form.errors().stream().map(FieldErrorDetail::field).toList();
    }
}
