package kz.sdu.dormfix.web;

import jakarta.validation.Valid;
import kz.sdu.dormfix.config.AuthUser;
import kz.sdu.dormfix.domain.ChatMessage;
import kz.sdu.dormfix.domain.Notice;
import kz.sdu.dormfix.domain.User;
import kz.sdu.dormfix.exception.ApiException;
import kz.sdu.dormfix.service.Locations;
import kz.sdu.dormfix.dto.Dtos.*;
import kz.sdu.dormfix.repository.ChatMessageRepository;
import kz.sdu.dormfix.moderation.ModerationService;
import kz.sdu.dormfix.repository.NoticeRepository;
import kz.sdu.dormfix.service.Mapper;
import kz.sdu.dormfix.service.NotificationService;
import kz.sdu.dormfix.service.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Block chats (one per dormitory block), campus notices and personal notifications. */
@RestController
@RequestMapping("/api")
public class CommunityController {

    private final ChatMessageRepository chat;
    private final NoticeRepository notices;
    private final NotificationService notifications;
    private final UserService userService;

    private final ModerationService moderation;

    public CommunityController(ChatMessageRepository chat, NoticeRepository notices,
                               NotificationService notifications, UserService userService,
                               ModerationService moderation) {
        this.chat = chat;
        this.notices = notices;
        this.notifications = notifications;
        this.userService = userService;
        this.moderation = moderation;
    }

    // ---------- chat (the client polls with ?afterId= to get only new messages) ----------

    /** Which block's chat the caller may use: students their own block, staff any block they ask for. */
    private String block(AuthUser me, String requested) {
        if (me.isStudent()) {
            User u = userService.get(me.id());
            if (u.getDorm() == null || u.getDorm().isBlank()) throw ApiException.badRequest("Set your dorm in the profile to use the block chat");
            if (requested != null && !requested.isBlank() && !requested.trim().equalsIgnoreCase(u.getDorm())) {
                throw ApiException.forbidden("You can only use the chat of your own block");
            }
            return u.getDorm();
        }
        if (requested == null || requested.isBlank()) throw ApiException.badRequest("Choose a block");
        return Locations.dorm(requested);
    }

    @GetMapping("/chat")
    @Transactional(readOnly = true)
    public List<ChatMessageDto> messages(@AuthenticationPrincipal AuthUser me,
                                         @RequestParam(required = false) String dorm,
                                         @RequestParam(required = false) Long afterId) {
        String d = block(me, dorm);
        List<ChatMessage> list;
        if (afterId != null) {
            list = chat.findByDormAndIdGreaterThanOrderByIdAsc(d, afterId);
        } else {
            list = new ArrayList<>(chat.findTop200ByDormOrderByIdDesc(d));
            Collections.reverse(list);
        }
        return list.stream().map(Mapper::chat).toList();
    }

    @PostMapping("/chat")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public ChatMessageDto send(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody ChatPost dto) {
        String d = block(me, dto.dorm());
        String text = dto.text().trim();
        moderation.check(me.id(), ModerationService.Channel.CHAT, text);
        ChatMessage m = new ChatMessage();
        m.setAuthor(userService.get(me.id()));
        m.setDorm(d);
        m.setText(text);
        return Mapper.chat(chat.save(m));
    }

    /** An author removes their own message; an administrator removes any message. */
    @DeleteMapping("/chat/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void deleteMessage(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        ChatMessage m = chat.findById(id).orElseThrow(() -> ApiException.notFound("Message"));
        if (!me.isAdmin() && !m.getAuthor().getId().equals(me.id())) throw ApiException.forbidden("You can only delete your own messages");
        chat.delete(m);
    }

    /** Administrators: delete chosen messages of a block chat, or clear the whole chat of the block. */
    @PostMapping("/chat/clear")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public DeletedDto clearChat(@RequestBody ClearRequest dto) {
        String d = Locations.dorm(dto.dorm());
        if (dto.all()) {
            int n = (int) chat.countByDorm(d);
            chat.deleteByDorm(d);
            return new DeletedDto(n);
        }
        List<ChatMessage> found = chat.findAllById(dto.ids() == null ? List.<Long>of() : dto.ids()).stream()
                .filter(m -> d.equals(m.getDorm())).toList();
        chat.deleteAll(found);
        return new DeletedDto(found.size());
    }

    // ---------- campus notices ----------

    @GetMapping("/notices")
    public List<NoticeDto> notices() {
        return notices.findTop20ByOrderByCreatedAtDesc().stream().map(Mapper::notice).toList();
    }

    @PostMapping("/notices")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public NoticeDto createNotice(@Valid @RequestBody CreateNotice dto) {
        Notice n = new Notice();
        n.setTitle(dto.title().trim());
        n.setBody(dto.body() == null ? null : dto.body().trim());
        n = notices.save(n);
        String text = n.getBody() == null ? "" : n.getBody();
        userService.students().forEach(s -> notifications.notify(s, "Campus notice: " + dto.title().trim(), text, null));
        userService.workers().forEach(w -> notifications.notify(w, "Campus notice: " + dto.title().trim(), text, null));
        return Mapper.notice(n);
    }

    @DeleteMapping("/notices/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteNotice(@PathVariable Long id) {
        notices.deleteById(id);
    }

    // ---------- notifications ----------

    @GetMapping("/notifications")
    public List<NotificationDto> notifications(@AuthenticationPrincipal AuthUser me) {
        return notifications.list(me.id());
    }

    @GetMapping("/notifications/unread-count")
    public UnreadCount unread(@AuthenticationPrincipal AuthUser me) {
        return new UnreadCount(notifications.unread(me.id()));
    }

    @PostMapping("/notifications/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        notifications.markRead(me.id(), id);
    }

    /** Deletes the caller's own notifications: chosen ones ({@code ids}) or all of them ({@code all}). */
    @PostMapping("/notifications/delete")
    public DeletedDto deleteNotifications(@AuthenticationPrincipal AuthUser me, @RequestBody ClearRequest dto) {
        return new DeletedDto(notifications.delete(me.id(), dto.ids(), dto.all()));
    }

    @PostMapping("/notifications/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllRead(@AuthenticationPrincipal AuthUser me) {
        notifications.markAllRead(me.id());
    }
}
