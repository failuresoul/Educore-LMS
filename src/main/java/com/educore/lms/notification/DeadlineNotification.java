package com.educore.lms.notification;

import java.time.Instant;

/**
 * Design Pattern: Bridge (abstraction = Notification, implementor = NotificationChannel).
 * Refined abstraction for assignment deadline reminders.
 */
public class DeadlineNotification extends Notification {

    private final String assignmentTitle;
    private final Instant dueAt;

    public DeadlineNotification(NotificationChannel channel, String assignmentTitle, Instant dueAt) {
        super(channel);
        this.assignmentTitle = assignmentTitle;
        this.dueAt = dueAt;
    }

    @Override
    public String title() {
        return "Upcoming Deadline: " + assignmentTitle;
    }

    @Override
    public String body() {
        return "Assignment '" + assignmentTitle + "' is due at " + dueAt + ". Please submit on time.";
    }

    @Override
    public String link() {
        return "/assignments";
    }
}
