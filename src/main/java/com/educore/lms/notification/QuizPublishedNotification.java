package com.educore.lms.notification;

import java.time.Instant;

/**
 * Design Pattern: Bridge (abstraction = Notification, implementor = NotificationChannel).
 * Refined abstraction for published quizzes.
 */
public class QuizPublishedNotification extends Notification {

    private final String quizTitle;
    private final Instant opensAt;

    public QuizPublishedNotification(NotificationChannel channel, String quizTitle, Instant opensAt) {
        super(channel);
        this.quizTitle = quizTitle;
        this.opensAt = opensAt;
    }

    @Override
    public String title() {
        return "Quiz Published: " + quizTitle;
    }

    @Override
    public String body() {
        return "Quiz '" + quizTitle + "' is available now (opens at " + opensAt + ").";
    }

    @Override
    public String link() {
        return "/quizzes";
    }
}
