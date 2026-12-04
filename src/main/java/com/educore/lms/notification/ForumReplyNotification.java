package com.educore.lms.notification;

/**
 * Design Pattern: Bridge (abstraction = Notification, implementor = NotificationChannel).
 * Refined abstraction for replies posted to a forum thread.
 */
public class ForumReplyNotification extends Notification {

    private final Long threadId;
    private final String threadTitle;
    private final String replierName;

    public ForumReplyNotification(NotificationChannel channel, Long threadId, String threadTitle, String replierName) {
        super(channel);
        this.threadId = threadId;
        this.threadTitle = threadTitle;
        this.replierName = replierName;
    }

    @Override
    public String title() {
        return "New reply: " + threadTitle;
    }

    @Override
    public String body() {
        return replierName + " replied to your thread '" + threadTitle + "'.";
    }

    @Override
    public String link() {
        return "/threads/" + threadId;
    }
}
