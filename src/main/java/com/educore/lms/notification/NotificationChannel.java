package com.educore.lms.notification;

import com.educore.lms.user.User;

/**
 * Design Pattern: Bridge (abstraction = Notification, implementor = NotificationChannel).
 * Defines the implementor interface for delivering notifications across different channels.
 */
public interface NotificationChannel {

    ChannelType type();

    void deliver(User recipient, String title, String body, String link);
}
