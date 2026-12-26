package com.clubee.server.modules.notification.service;

import com.clubee.server.modules.notification.api.*;
import com.clubee.server.modules.term.api.HandoverChanged;
import com.clubee.server.modules.term.api.HandoverItemsConfirmed;
import com.clubee.server.modules.term.api.HandoverCompleted;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
class HandoverNoticeListener {
    private final Notifier notifier;

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notifyCompletion(HandoverCompleted change) {
        send(change, change.members(), NotificationCategory.TERM, "Đã chuyển sang " + change.termName(),
            new NotificationTarget(NotificationTargetType.TERM, change.clubId(), change.termId().toString()));
        send(change, change.appointees(), NotificationCategory.POSITION, "Chức vụ nhiệm kỳ mới đã có hiệu lực",
            new NotificationTarget(NotificationTargetType.STRUCTURE, change.clubId(), null));
        for (var lead : change.leads()) {
            var recipients = new java.util.ArrayList<java.util.UUID>();
            if (lead.previous() != null) recipients.add(lead.previous());
            recipients.add(lead.next());
            send(change, recipients.stream().distinct().toList(), NotificationCategory.EVENT, "Đã bàn giao Trưởng BTC",
                new NotificationTarget(NotificationTargetType.EVENT, change.clubId(), lead.eventId().toString()));
        }
    }

    private void send(HandoverCompleted change, java.util.List<java.util.UUID> recipients, NotificationCategory category,
        String title, NotificationTarget target) {
        try {
            notifier.notify(recipients, new Notice(change.clubId(), category, title,
                "Chuyển giao " + change.termName() + " đã hoàn tất.", target, change.actorId()));
        } catch (RuntimeException error) {
            log.error("Handover completion notification failed for {} ({})", change.termId(), error.getClass().getSimpleName());
        }
    }

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notifyAppointees(HandoverChanged change) {
        if (change.newBoardMembers().isEmpty()) return;
        try {
            notifier.notify(change.newBoardMembers(), new Notice(change.clubId(), NotificationCategory.TERM,
                "Bạn được bầu vào ban chủ nhiệm " + change.termName(),
                "Mở phiên bàn giao để xem danh mục. Chức vụ mới chỉ có hiệu lực khi bàn giao hoàn tất.",
                new NotificationTarget(NotificationTargetType.HANDOVER, change.clubId(), change.handoverId().toString()), change.actorId()));
        } catch (RuntimeException error) {
            log.error("Handover notification failed for {} ({})", change.handoverId(), error.getClass().getSimpleName());
        }
    }

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notifySubstitution(HandoverItemsConfirmed change) {
        if (change.reason() == null || change.recipients().isEmpty()) return;
        try {
            notifier.notify(change.recipients(), new Notice(change.clubId(), NotificationCategory.TERM,
                change.items().size() + " mục bàn giao được xác nhận thay",
                "Các mục bàn giao được xác nhận thay. Lý do: " + change.reason(),
                new NotificationTarget(NotificationTargetType.HANDOVER, change.clubId(), change.handoverId().toString()), change.actorId()));
        } catch (RuntimeException error) {
            log.error("Handover substitute notification failed for {} ({})", change.handoverId(), error.getClass().getSimpleName());
        }
    }
}
