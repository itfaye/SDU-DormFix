package kz.sdu.dormfix.service;

import kz.sdu.dormfix.domain.Notification;
import kz.sdu.dormfix.domain.User;
import kz.sdu.dormfix.dto.Dtos.NotificationDto;
import kz.sdu.dormfix.repository.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class NotificationService {

    private final NotificationRepository notifications;
    private final UserService userService;

    public NotificationService(NotificationRepository notifications, UserService userService) {
        this.notifications = notifications;
        this.userService = userService;
    }

    public void notify(User recipient, String title, String text, Long requestId) {
        if (recipient == null) return;
        Notification n = new Notification();
        n.setRecipient(recipient);
        n.setTitle(title);
        n.setText(text);
        n.setRequestId(requestId);
        notifications.save(n);
    }

    public void notifyAdmins(String title, String text, Long requestId) {
        userService.admins().forEach(a -> notify(a, title, text, requestId));
    }

    @Transactional(readOnly = true)
    public List<NotificationDto> list(Long userId) {
        return notifications.findTop100ByRecipient_IdOrderByCreatedAtDesc(userId).stream()
                .map(Mapper::notification).toList();
    }

    public long unread(Long userId) {
        return notifications.countByRecipient_IdAndReadFalse(userId);
    }

    @Transactional
    public void markRead(Long userId, Long id) {
        notifications.findById(id)
                .filter(n -> n.getRecipient().getId().equals(userId))
                .ifPresent(n -> n.setRead(true));
    }

    @Transactional
    public void markAllRead(Long userId) {
        notifications.markAllRead(userId);
    }

    /** Deletes the user's own notifications: the chosen ones, or all of them. Other people's are never touched. */
    @Transactional
    public int delete(Long userId, java.util.List<Long> ids, boolean all) {
        if (all) return notifications.deleteAllOf(userId);
        return ids == null || ids.isEmpty() ? 0 : notifications.deleteOf(userId, ids);
    }
}
