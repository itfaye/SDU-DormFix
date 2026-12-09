package kz.sdu.dormfix.service;

import kz.sdu.dormfix.config.AuthUser;
import kz.sdu.dormfix.domain.DirectMessage;
import kz.sdu.dormfix.domain.MaintenanceRequest;
import kz.sdu.dormfix.domain.Role;
import kz.sdu.dormfix.domain.User;
import kz.sdu.dormfix.dto.Dtos.*;
import kz.sdu.dormfix.exception.ApiException;
import kz.sdu.dormfix.moderation.ModerationService;
import kz.sdu.dormfix.repository.DirectMessageRepository;
import kz.sdu.dormfix.repository.MaintenanceRequestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Private messages between a student and the dormitory administration (US29).
 * <p>
 * A student only ever sees their own conversation. Administrators share one inbox and can open any
 * student's conversation. Workers have no private messages. "Read" is recorded when the other side
 * opens the conversation, and drives the unread counters on both sides.
 */
@Service
@Transactional
public class MessageService {

    private final DirectMessageRepository messages;
    private final MaintenanceRequestRepository requests;
    private final UserService userService;
    private final NotificationService notifications;

    private final ModerationService moderation;

    public MessageService(DirectMessageRepository messages, MaintenanceRequestRepository requests,
                          UserService userService, NotificationService notifications,
                          ModerationService moderation) {
        this.messages = messages;
        this.requests = requests;
        this.userService = userService;
        this.notifications = notifications;
        this.moderation = moderation;
    }

    /**
     * Whose conversation is meant. A student always gets their own (a studentId sent by a student is
     * ignored, so there is no way to ask for somebody else's), an administrator must name a student.
     */
    private User conversationOwner(AuthUser me, Long studentId) {
        if (me.isStudent()) return userService.get(me.id());
        if (!me.isAdmin()) throw ApiException.forbidden("Private messages are between students and the dormitory office");
        if (studentId == null) throw ApiException.badRequest("Choose a student");
        User student = userService.get(studentId);
        if (student.getRole() != Role.STUDENT) throw ApiException.notFound("Student");
        return student;
    }

    private static Role otherSide(AuthUser me) {
        return me.isStudent() ? Role.ADMIN : Role.STUDENT;
    }

    /** Opens a conversation: returns its messages and marks what the other side wrote as read. */
    public ThreadDto thread(AuthUser me, Long studentId) {
        User student = conversationOwner(me, studentId);
        messages.markRead(student.getId(), otherSide(me), Instant.now());
        List<DirectMessage> list = new ArrayList<>(messages.findTop200ByStudent_IdOrderByIdDesc(student.getId()));
        Collections.reverse(list);
        return new ThreadDto(student.getId(), student.getFullName(), student.getDorm(), student.getRoom(),
                student.isActive(), list.stream().map(Mapper::direct).toList());
    }

    public DirectMessageDto send(AuthUser me, SendDirectMessage dto) {
        User student = conversationOwner(me, dto.studentId());
        if (!student.isActive()) throw ApiException.badRequest("This student's account is deactivated");
        String text = dto.text() == null ? "" : dto.text().trim();
        if (text.isEmpty()) throw ApiException.badRequest("Write a message first");
        moderation.check(me.id(), ModerationService.Channel.DIRECT, text);

        MaintenanceRequest request = null;
        if (dto.requestId() != null) {
            // Only a request of this very student may be linked, so nobody learns about other residents' requests.
            request = requests.findById(dto.requestId())
                    .filter(r -> r.getReporter().getId().equals(student.getId()))
                    .orElseThrow(() -> ApiException.notFound("Request"));
        }

        // Tell the other side only when this starts a new unread run, not for every single message.
        boolean firstUnread = messages.countByStudent_IdAndSender_RoleAndReadAtIsNull(student.getId(), me.role()) == 0;

        DirectMessage m = new DirectMessage();
        m.setStudent(student);
        m.setSender(userService.get(me.id()));
        m.setText(text);
        m.setRequest(request);
        m = messages.save(m);

        if (firstUnread) {
            Long requestId = request == null ? null : request.getId();
            if (me.isStudent()) {
                notifications.notifyAdmins("New message from " + student.getFullName(), preview(text), requestId);
            } else {
                notifications.notify(student, "New message from the dormitory office", preview(text), requestId);
            }
        }
        return Mapper.direct(m);
    }

    /** Administrators: delete chosen messages of one student's conversation, or the whole conversation. */
    public DeletedDto delete(AuthUser me, ClearRequest dto) {
        if (!me.isAdmin()) throw ApiException.forbidden("Only the dormitory office can delete private messages");
        User student = conversationOwner(me, dto.studentId());
        if (dto.all()) {
            int n = (int) messages.countByStudent_Id(student.getId());
            messages.deleteByStudent_Id(student.getId());
            return new DeletedDto(n);
        }
        List<DirectMessage> found = messages.findAllById(dto.ids() == null ? List.<Long>of() : dto.ids()).stream()
                .filter(m -> m.getStudent().getId().equals(student.getId())).toList();
        messages.deleteAll(found);
        return new DeletedDto(found.size());
    }

    /** Conversations of the signed-in user: one for a student, the whole inbox for an administrator. */
    @Transactional(readOnly = true)
    public List<ConversationDto> conversations(AuthUser me) {
        if (me.isStudent()) {
            User s = userService.get(me.id());
            DirectMessage last = messages.findTop200ByStudent_IdOrderByIdDesc(s.getId()).stream().findFirst().orElse(null);
            long unread = messages.countByStudent_IdAndSender_RoleAndReadAtIsNull(s.getId(), Role.ADMIN);
            return List.of(conversation(s, last, unread));
        }
        if (!me.isAdmin()) throw ApiException.forbidden("Private messages are between students and the dormitory office");

        Map<Long, Long> unread = new HashMap<>();
        for (Object[] row : messages.unreadPerConversation(Role.STUDENT)) {
            unread.put((Long) row[0], (Long) row[1]);
        }
        return messages.latestPerConversation().stream()
                .map(m -> conversation(m.getStudent(), m, unread.getOrDefault(m.getStudent().getId(), 0L)))
                .toList();
    }

    /** Unread messages for the sidebar badge. */
    @Transactional(readOnly = true)
    public long unread(AuthUser me) {
        if (me.isStudent()) return messages.countByStudent_IdAndSender_RoleAndReadAtIsNull(me.id(), Role.ADMIN);
        if (me.isAdmin()) return messages.countBySender_RoleAndReadAtIsNull(Role.STUDENT);
        return 0;
    }

    private static ConversationDto conversation(User student, DirectMessage last, long unread) {
        return new ConversationDto(student.getId(), student.getFullName(), student.getDorm(), student.getRoom(),
                student.isActive(), last == null ? null : last.getText(),
                last == null ? null : last.getSender().getRole(), last == null ? null : last.getCreatedAt(), unread);
    }

    private static String preview(String text) {
        return text.length() <= 120 ? text : text.substring(0, 117) + "...";
    }
}
