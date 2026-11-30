package com.educore.lms.notification;

import com.educore.lms.course.Course;

/**
 * Design Pattern: Bridge (abstraction = Notification, implementor = NotificationChannel).
 * Refined abstraction for course notices.
 */
public class NoticeNotification extends Notification {

    private final String noticeTitle;
    private final Course course;

    public NoticeNotification(NotificationChannel channel, String noticeTitle, Course course) {
        super(channel);
        this.noticeTitle = noticeTitle;
        this.course = course;
    }

    @Override
    public String title() {
        return "Notice: " + noticeTitle;
    }

    @Override
    public String body() {
        String courseName = course != null ? course.getTitle() : "Course";
        return "A new notice '" + noticeTitle + "' has been posted in " + courseName + ".";
    }

    @Override
    public String link() {
        if (course != null && course.getId() != null) {
            return "/courses/" + course.getId() + "/notices";
        }
        return "/notices";
    }
}
