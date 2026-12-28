package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.text.DateText;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.NotificationTargetType;
import com.clubee.server.modules.notification.api.Notifier;
import com.clubee.server.modules.recruitment.entity.InterviewSlot;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import java.util.Collection;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class RecruitmentNotices {
    private final Notifier notifier;

    void slotOpened(Recruitment recruitment, InterviewSlot slot, Collection<UUID> applicants, UUID actorId) {
        toApplicants(recruitment, applicants, ": đã có ca phỏng vấn", "Ca " + textOf(slot) + ". Chọn ca phù hợp ở trang đợt tuyển.", actorId);
    }

    void slotMoved(Recruitment recruitment, InterviewSlot slot, Collection<UUID> applicants, UUID actorId) {
        toApplicants(recruitment, applicants, ": ca phỏng vấn đổi giờ hoặc nơi", "Ca của bạn nay là " + textOf(slot) + ".", actorId);
    }

    void slotCancelled(Recruitment recruitment, InterviewSlot slot, Collection<UUID> applicants, UUID actorId) {
        toApplicants(recruitment, applicants, ": ca phỏng vấn bị hủy", "Ca " + textOf(slot) + " đã hủy. Chọn lại ca khác ở trang đợt tuyển.", actorId);
    }

    private void toApplicants(Recruitment recruitment, Collection<UUID> applicants, String event, String body, UUID actorId) {
        notifier.notify(applicants, new Notice(recruitment.getClubId(), NotificationCategory.RECRUITMENT, recruitment.getName() + event, body,
            new NotificationTarget(NotificationTargetType.APPLICATION, null, recruitment.getId().toString()), actorId));
    }

    private static String textOf(InterviewSlot slot) {
        return DateText.dateTime(slot.getStartsAt()) + " tại " + slot.getLocation();
    }
}
