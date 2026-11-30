package com.educore.lms.notification;

import com.educore.lms.user.User;

/**
 * Design Pattern: Bridge (abstraction = Notification, implementor = NotificationChannel).
 * Defines the abstract notification component containing an implementor reference.
 */
public abstract class Notification {

    protected final NotificationChannel channel;

    protected Notification(NotificationChannel channel) {
        this.channel = channel;
    }

    abstract String title();

    abstract String body();

    abstract String link();

    public void sendTo(User u) {
        channel.deliver(u, title(), body(), link());
    }
}
