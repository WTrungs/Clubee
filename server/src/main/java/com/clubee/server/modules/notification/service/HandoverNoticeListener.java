package com.clubee.server.modules.notification.service;

import com.clubee.server.modules.notification.api.*;
import com.clubee.server.modules.term.api.HandoverChanged;
import com.clubee.server.modules.term.api.HandoverItemsConfirmed;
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
