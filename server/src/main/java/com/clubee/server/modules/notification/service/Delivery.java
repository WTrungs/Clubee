package com.clubee.server.modules.notification.service;

import com.clubee.server.modules.notification.entity.Notification;

record Delivery(Notification notification, int recipientCount) {
}
