package com.educore.lms.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import com.educore.lms.course.Course;
import com.educore.lms.user.User;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Design Pattern: Bridge (abstraction = Notification, implementor = NotificationChannel).
 * Unit tests verifying that notifications render their content correctly and can be paired
 * with any channel without coupling.
 */
@ExtendWith(MockitoExtension.class)
class BridgeTest {

    @Mock
    private NotificationChannel channel1;

    @Mock
    private NotificationChannel channel2;

    @Mock
    private AppNotificationRepository appNotificationRepository;

    private User recipient;

    @BeforeEach
    void setUp() {
        recipient = User.builder()
                .fullName("Jane Doe")
                .email("jane@example.com")
                .build();
        recipient.setId(10L);
    }

    @Test
    void noticeNotification_rendersCorrectTitleBodyAndLink() {
        Course course = Course.builder().title("Distributed Systems").build();
        course.setId(42L);

        NoticeNotification notification = new NoticeNotification(channel1, "Midterm Exam Scope", course);

        assertThat(notification.title()).isEqualTo("Notice: Midterm Exam Scope");
        assertThat(notification.body()).contains("Midterm Exam Scope").contains("Distributed Systems");
        assertThat(notification.link()).isEqualTo("/courses/42/notices");

        notification.sendTo(recipient);
        verify(channel1).deliver(recipient, notification.title(), notification.body(), notification.link());
    }

    @Test
    void deadlineNotification_rendersCorrectTitleBodyAndLink() {
        Instant deadline = Instant.parse("2026-12-15T23:59:59Z");
        DeadlineNotification notification = new DeadlineNotification(channel1, "Project Milestone 1", deadline);

        assertThat(notification.title()).isEqualTo("Upcoming Deadline: Project Milestone 1");
        assertThat(notification.body()).contains("Project Milestone 1").contains(deadline.toString());
        assertThat(notification.link()).isEqualTo("/assignments");

        notification.sendTo(recipient);
        verify(channel1).deliver(recipient, notification.title(), notification.body(), notification.link());
    }

    @Test
    void gradeNotification_rendersCorrectTitleBodyAndLink() {
        GradeNotification notification = new GradeNotification(channel1, "Quiz 3", 95.5, "A");

        assertThat(notification.title()).isEqualTo("Grade Posted: Quiz 3");
        assertThat(notification.body()).contains("Quiz 3").contains("95.5").contains("A");
        assertThat(notification.link()).isEqualTo("/grades");

        notification.sendTo(recipient);
        verify(channel1).deliver(recipient, notification.title(), notification.body(), notification.link());
    }

    @Test
    void quizPublishedNotification_rendersCorrectTitleBodyAndLink() {
        Instant opensAt = Instant.parse("2026-12-01T10:00:00Z");
        QuizPublishedNotification notification = new QuizPublishedNotification(channel1, "Design Patterns Quiz", opensAt);

        assertThat(notification.title()).isEqualTo("Quiz Published: Design Patterns Quiz");
        assertThat(notification.body()).contains("Design Patterns Quiz").contains(opensAt.toString());
        assertThat(notification.link()).isEqualTo("/quizzes");

        notification.sendTo(recipient);
        verify(channel1).deliver(recipient, notification.title(), notification.body(), notification.link());
    }

    @Test
    void sameNotification_worksWithBothChannels() {
        NoticeNotification notificationForChannel1 = new NoticeNotification(channel1, "Campus Closure", null);
        NoticeNotification notificationForChannel2 = new NoticeNotification(channel2, "Campus Closure", null);

        notificationForChannel1.sendTo(recipient);
        notificationForChannel2.sendTo(recipient);

        verify(channel1).deliver(recipient, "Notice: Campus Closure", notificationForChannel1.body(), "/notices");
        verify(channel2).deliver(recipient, "Notice: Campus Closure", notificationForChannel2.body(), "/notices");
    }

    @Test
    void inAppChannel_savesAppNotificationEntity() {
        InAppChannel inAppChannel = new InAppChannel(appNotificationRepository);
        inAppChannel.deliver(recipient, "Hello Title", "Hello Body", "/target");

        ArgumentCaptor<AppNotification> captor = ArgumentCaptor.forClass(AppNotification.class);
        verify(appNotificationRepository).save(captor.capture());

        AppNotification saved = captor.getValue();
        assertThat(saved.getRecipient()).isEqualTo(recipient);
        assertThat(saved.getTitle()).isEqualTo("Hello Title");
        assertThat(saved.getBody()).isEqualTo("Hello Body");
        assertThat(saved.getLink()).isEqualTo("/target");
        assertThat(saved.getType()).isEqualTo(ChannelType.IN_APP);
        assertThat(saved.isRead()).isFalse();
    }
}
