package com.educore.lms.notification;

import org.springframework.stereotype.Component;

@Component
public class NotificationMapper {

    public NotificationResponse toResponse(AppNotification notification) {
        if (notification == null) {
            return null;
        }
        return new NotificationResponse(
                notification.getId(),
                notification.getRecipient() != null ? notification.getRecipient().getId() : null,
                notification.getRecipient() != null ? notification.getRecipient().getEmail() : null,
                notification.getTitle(),
                notification.getBody(),
                notification.getLink(),
                notification.getType(),
                notification.isRead(),
                notification.getCreatedAt()
        );
    }
}
