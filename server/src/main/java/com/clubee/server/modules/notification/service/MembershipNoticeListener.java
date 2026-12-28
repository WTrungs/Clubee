package com.clubee.server.modules.notification.service;

import com.clubee.server.modules.member.api.MembershipNotice;
import com.clubee.server.modules.notification.api.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
class MembershipNoticeListener {
    private final Notifier notifier;

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notify(MembershipNotice notice) {
        if (notice.recipients().isEmpty()) return;
        try {
            notifier.notify(notice.recipients(), new Notice(notice.clubId(), NotificationCategory.MEMBERSHIP,
                notice.title(), notice.body(), new NotificationTarget(NotificationTargetType.MEMBERS, notice.clubId(), null), notice.actorId()));
        } catch (RuntimeException error) {
            log.error("Membership notification failed ({})", error.getClass().getSimpleName());
        }
    }
}
