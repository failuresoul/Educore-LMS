package com.educore.lms.notification;

import com.educore.lms.common.exception.ForbiddenOperationException;
import com.educore.lms.common.exception.ResourceNotFoundException;
import com.educore.lms.user.User;
import com.educore.lms.user.UserRepository;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service acting as a facade for user notifications across delivery channels.
 */
@Service
public class NotificationService {

    private final AppNotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final NotificationMapper notificationMapper;
    private final Map<ChannelType, NotificationChannel> channelRegistry = new EnumMap<>(ChannelType.class);

    public NotificationService(
            AppNotificationRepository notificationRepository,
            UserRepository userRepository,
            NotificationMapper notificationMapper,
            List<NotificationChannel> channels
    ) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.notificationMapper = notificationMapper;
        for (NotificationChannel channel : channels) {
            this.channelRegistry.put(channel.type(), channel);
        }
    }

    /**
     * Sends notifications to multiple users across requested delivery channels.
     * <p>
     * <b>Bridge Pattern Mechanics:</b>
     * By decoupling the abstraction hierarchy ({@link Notification} and refined subclasses such as
     * {@link NoticeNotification}, {@link DeadlineNotification}, {@link GradeNotification}, and
     * {@link QuizPublishedNotification}) from the implementor hierarchy ({@link NotificationChannel}
     * implementations like {@link InAppChannel} and {@link EmailChannel}), any message type can work
     * with any channel without creating an exponential Cartesian product of \(N \times M\) classes
     * (e.g. EmailNoticeNotification, InAppNoticeNotification, EmailDeadlineNotification, etc.).
     * Adding a new notification category requires only 1 new {@link Notification} subclass, and adding
     * a new delivery channel requires only 1 new {@link NotificationChannel} implementor.
     * </p>
     *
     * @param recipients users who should receive the notification
     * @param factory factory function producing a {@link Notification} given a concrete {@link NotificationChannel}
     * @param channels the set of channels across which the notification should be dispatched
     */
    @Transactional
    public void notifyUsers(
            Collection<User> recipients,
            Function<NotificationChannel, Notification> factory,
            Set<ChannelType> channels
    ) {
        if (recipients == null || recipients.isEmpty() || factory == null || channels == null || channels.isEmpty()) {
            return;
        }

        for (ChannelType channelType : channels) {
            NotificationChannel channel = channelRegistry.get(channelType);
            if (channel == null) {
                continue;
            }
            Notification notification = factory.apply(channel);
            for (User user : recipients) {
                notification.sendTo(user);
            }
        }
    }

    @Transactional(readOnly = true)
    public Page<NotificationResponse> getMyNotifications(String email, Pageable pageable) {
        Pageable sortedPageable = PageRequest.of(
                pageable.getPageNumber(),
                pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "createdAt")
        );
        return notificationRepository.findByRecipientEmailOrderByCreatedAtDesc(email, sortedPageable)
                .map(notificationMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public UnreadCountResponse getUnreadCount(String email) {
        long count = notificationRepository.countByRecipientEmailAndReadFalse(email);
        return new UnreadCountResponse(count);
    }

    @Transactional
    public NotificationResponse markAsRead(Long id, String email) {
        AppNotification notification = notificationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found with id: " + id));

        if (notification.getRecipient() == null || !email.equalsIgnoreCase(notification.getRecipient().getEmail())) {
            throw new ForbiddenOperationException("You are not authorized to access this notification");
        }

        notification.setRead(true);
        AppNotification saved = notificationRepository.save(notification);
        return notificationMapper.toResponse(saved);
    }

    @Transactional
    public void markAllAsRead(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));
        notificationRepository.markAllAsReadByRecipientId(user.getId());
    }
}
