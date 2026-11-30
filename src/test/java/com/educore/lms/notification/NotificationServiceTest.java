package com.educore.lms.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.educore.lms.common.exception.ForbiddenOperationException;
import com.educore.lms.common.exception.ResourceNotFoundException;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private AppNotificationRepository notificationRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private NotificationChannel inAppChannel;

    @Mock
    private NotificationChannel emailChannel;

    private NotificationMapper notificationMapper;
    private NotificationService notificationService;

    private User student1;
    private User student2;

    @BeforeEach
    void setUp() {
        notificationMapper = new NotificationMapper();

        when(inAppChannel.type()).thenReturn(ChannelType.IN_APP);
        when(emailChannel.type()).thenReturn(ChannelType.EMAIL);

        notificationService = new NotificationService(
                notificationRepository,
                userRepository,
                notificationMapper,
                List.of(inAppChannel, emailChannel)
        );

        student1 = User.builder()
                .fullName("Alice Student")
                .email("alice@educore.edu")
                .build();
        student1.setId(101L);

        student2 = User.builder()
                .fullName("Bob Student")
                .email("bob@educore.edu")
                .build();
        student2.setId(102L);
    }

    @Test
    void notifyUsers_multipleRecipientsAndChannels_deliversToAll() {
        Instant deadline = Instant.parse("2026-12-10T18:00:00Z");

        notificationService.notifyUsers(
                List.of(student1, student2),
                channel -> new DeadlineNotification(channel, "Lab 4", deadline),
                Set.of(ChannelType.IN_APP, ChannelType.EMAIL)
        );

        verify(inAppChannel).deliver(student1, "Upcoming Deadline: Lab 4", "Assignment 'Lab 4' is due at " + deadline + ". Please submit on time.", "/assignments");
        verify(inAppChannel).deliver(student2, "Upcoming Deadline: Lab 4", "Assignment 'Lab 4' is due at " + deadline + ". Please submit on time.", "/assignments");
        verify(emailChannel).deliver(student1, "Upcoming Deadline: Lab 4", "Assignment 'Lab 4' is due at " + deadline + ". Please submit on time.", "/assignments");
        verify(emailChannel).deliver(student2, "Upcoming Deadline: Lab 4", "Assignment 'Lab 4' is due at " + deadline + ". Please submit on time.", "/assignments");
    }

    @Test
    void getMyNotifications_returnsPaginatedList() {
        Pageable pageable = PageRequest.of(0, 10);
        AppNotification notification = AppNotification.builder()
                .recipient(student1)
                .title("Notice")
                .body("Notice body")
                .link("/notices")
                .type(ChannelType.IN_APP)
                .read(false)
                .createdAt(Instant.now())
                .build();
        notification.setId(1L);

        when(notificationRepository.findByRecipientEmailOrderByCreatedAtDesc(any(), any()))
                .thenReturn(new PageImpl<>(List.of(notification)));

        Page<NotificationResponse> result = notificationService.getMyNotifications("alice@educore.edu", pageable);

        assertThat(result).hasSize(1);
        assertThat(result.getContent().getFirst().title()).isEqualTo("Notice");
        assertThat(result.getContent().getFirst().recipientEmail()).isEqualTo("alice@educore.edu");
    }

    @Test
    void getUnreadCount_returnsExpectedCount() {
        when(notificationRepository.countByRecipientEmailAndReadFalse("alice@educore.edu")).thenReturn(7L);

        UnreadCountResponse response = notificationService.getUnreadCount("alice@educore.edu");

        assertThat(response.count()).isEqualTo(7L);
    }

    @Test
    void markAsRead_byOwner_marksReadSuccessfully() {
        AppNotification notification = AppNotification.builder()
                .recipient(student1)
                .title("Grade")
                .body("Grade body")
                .read(false)
                .build();
        notification.setId(5L);

        when(notificationRepository.findById(5L)).thenReturn(Optional.of(notification));
        when(notificationRepository.save(any(AppNotification.class))).thenAnswer(inv -> inv.getArgument(0));

        NotificationResponse response = notificationService.markAsRead(5L, "alice@educore.edu");

        assertThat(response.read()).isTrue();
        assertThat(notification.isRead()).isTrue();
        verify(notificationRepository).save(notification);
    }

    @Test
    void markAsRead_byOtherUser_throwsForbiddenOperationException() {
        AppNotification notification = AppNotification.builder()
                .recipient(student1)
                .title("Grade")
                .body("Grade body")
                .read(false)
                .build();
        notification.setId(5L);

        when(notificationRepository.findById(5L)).thenReturn(Optional.of(notification));

        assertThatThrownBy(() -> notificationService.markAsRead(5L, "bob@educore.edu"))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("not authorized");

        verify(notificationRepository, never()).save(any(AppNotification.class));
    }

    @Test
    void markAsRead_notFound_throwsResourceNotFoundException() {
        when(notificationRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> notificationService.markAsRead(999L, "alice@educore.edu"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Notification not found with id: 999");
    }

    @Test
    void markAllAsRead_existingUser_marksAllRead() {
        when(userRepository.findByEmail("alice@educore.edu")).thenReturn(Optional.of(student1));
        when(notificationRepository.markAllAsReadByRecipientId(101L)).thenReturn(3);

        notificationService.markAllAsRead("alice@educore.edu");

        verify(notificationRepository).markAllAsReadByRecipientId(101L);
    }
}
