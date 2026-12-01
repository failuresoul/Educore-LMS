package com.educore.lms.notification;

import com.educore.lms.user.User;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Design Pattern: Bridge (abstraction = Notification, implementor = NotificationChannel).
 * Concrete implementor that simulates email notification delivery via SLF4J logging.
 * Structured so that a real JavaMailSender can be plugged in later without touching the abstraction.
 */
@Slf4j
@Component
public class EmailChannel implements NotificationChannel {

    @Override
    public ChannelType type() {
        return ChannelType.EMAIL;
    }

    @Override
    public void deliver(User recipient, String title, String body, String link) {
        log.info("Sending Email to recipient [{} <{}>] - Subject: '{}', Body: '{}', Link: '{}'",
                recipient.getFullName(), recipient.getEmail(), title, body, link);
    }
}
