package com.educore.lms.notification;

import com.educore.lms.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Design Pattern: Bridge (abstraction = Notification, implementor = NotificationChannel).
 * Concrete implementor that delivers notifications in-app by persisting AppNotification records.
 */
@Component
@RequiredArgsConstructor
public class InAppChannel implements NotificationChannel {

    private final AppNotificationRepository notificationRepository;

    @Override
    public ChannelType type() {
        return ChannelType.IN_APP;
    }

    @Override
    public void deliver(User recipient, String title, String body, String link) {
        AppNotification notification = AppNotification.builder()
                .recipient(recipient)
                .title(title)
                .body(body)
                .link(link)
                .type(ChannelType.IN_APP)
                .read(false)
                .build();
        notificationRepository.save(notification);
    }
}
