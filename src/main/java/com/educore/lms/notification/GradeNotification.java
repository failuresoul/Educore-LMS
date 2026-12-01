package com.educore.lms.notification;

/**
 * Design Pattern: Bridge (abstraction = Notification, implementor = NotificationChannel).
 * Refined abstraction for graded assessment items.
 */
public class GradeNotification extends Notification {

    private final String itemTitle;
    private final Double marks;
    private final String letter;

    public GradeNotification(NotificationChannel channel, String itemTitle, Double marks, String letter) {
        super(channel);
        this.itemTitle = itemTitle;
        this.marks = marks;
        this.letter = letter;
    }

    @Override
    public String title() {
        return "Grade Posted: " + itemTitle;
    }

    @Override
    public String body() {
        return "Your grade for '" + itemTitle + "' has been published. Marks: " + marks + " (Grade: " + letter + ").";
    }

    @Override
    public String link() {
        return "/grades";
    }
}
