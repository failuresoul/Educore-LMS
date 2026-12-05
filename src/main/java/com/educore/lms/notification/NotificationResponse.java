package com.educore.lms.notification;

import java.time.Instant;

public record NotificationResponse(
        Long id,
        Long recipientId,
        String recipientEmail,
        String title,
        String body,
        String link,
        ChannelType type,
        boolean read,
        Instant createdAt
) {
}
