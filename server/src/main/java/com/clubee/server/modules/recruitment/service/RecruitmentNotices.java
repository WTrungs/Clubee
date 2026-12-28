package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.text.DateText;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.NotificationTargetType;
import com.clubee.server.modules.notification.api.Notifier;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.recruitment.entity.InterviewSlot;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.entity.RecruitmentApplication;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class RecruitmentNotices {
    private static final String CALL_NEXT = "Có thể gọi người dự bị kế tiếp của ban.";

    private final Notifier notifier;
    private final ClubAccess access;
    private final AccountDirectory accounts;

    void slotOpened(Recruitment recruitment, InterviewSlot slot, Collection<UUID> applicants, UUID actorId) {
        toApplicants(recruitment, applicants, ": đã có ca phỏng vấn", "Ca " + textOf(slot) + ". Chọn ca phù hợp ở trang đợt tuyển.", actorId);
    }

    void slotMoved(Recruitment recruitment, InterviewSlot slot, Collection<UUID> applicants, UUID actorId) {
        toApplicants(recruitment, applicants, ": ca phỏng vấn đổi giờ hoặc nơi", "Ca của bạn nay là " + textOf(slot) + ".", actorId);
    }

    void slotCancelled(Recruitment recruitment, InterviewSlot slot, Collection<UUID> applicants, UUID actorId) {
        toApplicants(recruitment, applicants, ": ca phỏng vấn bị hủy", "Ca " + textOf(slot) + " đã hủy. Chọn lại ca khác ở trang đợt tuyển.", actorId);
    }

    void resultDecided(Recruitment recruitment, RecruitmentApplication application, UUID actorId) {
        var department = application.getOutcomeDepartmentName();
        switch (application.getStatus()) {
            case ADMITTED -> toApplicants(recruitment, applicant(application), ": Trúng tuyển", admittedText(application), actorId);
            case RESERVE -> toApplicants(recruitment, applicant(application), ": Dự bị",
                "Bạn ở danh sách dự bị của ban " + department + ", thứ tự " + application.getReserveOrder() + ". CLB sẽ báo nếu có chỗ.", actorId);
            default -> toApplicants(recruitment, applicant(application), ": Chưa trúng tuyển", "Cảm ơn bạn đã ứng tuyển. Lần này bạn chưa trúng tuyển.", actorId);
        }
    }

    void resultsPublished(Recruitment recruitment, long admitted, Instant respondBy, UUID actorId) {
        toBoard(recruitment, "Đã chốt kết quả " + recruitment.getName(),
            admitted + " người trúng tuyển, hạn nhận kết quả " + DateText.dateTime(respondBy) + ".", actorId);
    }

    void reserveAdmitted(Recruitment recruitment, RecruitmentApplication application, UUID actorId) {
        toApplicants(recruitment, applicant(application), ": Trúng tuyển từ danh sách dự bị", admittedText(application), actorId);
    }

    void admissionAccepted(Recruitment recruitment, RecruitmentApplication application, String department) {
        toBoard(recruitment, nameOf(application) + " đã nhận kết quả " + recruitment.getName(), "Vào ban " + department + ".",
            application.getAccountId());
    }

    void admissionDeclined(Recruitment recruitment, RecruitmentApplication application) {
        toBoard(recruitment, nameOf(application) + " từ chối nhận kết quả " + recruitment.getName(), CALL_NEXT, application.getAccountId());
    }

    void admissionExpired(Recruitment recruitment, RecruitmentApplication application) {
        send(recruitment, applicant(application), "Đã quá hạn nhận kết quả " + recruitment.getName(), "Ban chủ nhiệm có thể gọi người dự bị vào suất này.",
            applicationTarget(recruitment), null);
        toBoard(recruitment, nameOf(application) + " quá hạn nhận kết quả " + recruitment.getName(), CALL_NEXT, null);
    }

    String nameOf(RecruitmentApplication application) {
        var id = application.getAccountId();
        var name = accounts.namesOf(List.of(id)).get(id);
        return name == null ? application.getApplicantName() : name.fullName();
    }

    private void toBoard(Recruitment recruitment, String title, String body, UUID actorId) {
        send(recruitment, access.holdersOf(recruitment.getClubId(), Permission.REC_01, AccessScope.club()), title, body,
            new NotificationTarget(NotificationTargetType.RECRUITMENT, recruitment.getClubId(), recruitment.getId().toString()), actorId);
    }

    private void toApplicants(Recruitment recruitment, Collection<UUID> applicants, String event, String body, UUID actorId) {
        send(recruitment, applicants, recruitment.getName() + event, body, applicationTarget(recruitment), actorId);
    }

    private void send(Recruitment recruitment, Collection<UUID> recipients, String title, String body, NotificationTarget target, UUID actorId) {
        notifier.notify(recipients, new Notice(recruitment.getClubId(), NotificationCategory.RECRUITMENT, title, body, target, actorId));
    }

    private static NotificationTarget applicationTarget(Recruitment recruitment) {
        return new NotificationTarget(NotificationTargetType.APPLICATION, null, recruitment.getId().toString());
    }

    private static List<UUID> applicant(RecruitmentApplication application) {
        return List.of(application.getAccountId());
    }

    private static String admittedText(RecruitmentApplication application) {
        return "Bạn trúng tuyển vào ban " + application.getOutcomeDepartmentName() + ". Nhận kết quả trước " + DateText.dateTime(application.getRespondBy()) + ".";
    }

    private static String textOf(InterviewSlot slot) {
        return DateText.dateTime(slot.getStartsAt()) + " tại " + slot.getLocation();
    }
}
