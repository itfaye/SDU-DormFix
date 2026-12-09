package kz.sdu.dormfix.web;

import jakarta.validation.Valid;
import kz.sdu.dormfix.config.AuthUser;
import kz.sdu.dormfix.domain.ChatMessage;
import kz.sdu.dormfix.domain.Notice;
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

/** Dorm chat, campus notices and personal notifications. */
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

    @GetMapping("/chat")
    @Transactional(readOnly = true)
    public List<ChatMessageDto> messages(@RequestParam(required = false) Long afterId) {
        List<ChatMessage> list;
        if (afterId != null) {
            list = chat.findByIdGreaterThanOrderByIdAsc(afterId);
        } else {
            list = new ArrayList<>(chat.findTop200ByOrderByIdDesc());
            Collections.reverse(list);
        }
        return list.stream().map(Mapper::chat).toList();
    }

    @PostMapping("/chat")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public ChatMessageDto send(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody SendMessage dto) {
        String text = dto.text().trim();
        moderation.check(me.id(), ModerationService.Channel.CHAT, text);
        ChatMessage m = new ChatMessage();
        m.setAuthor(userService.get(me.id()));
        m.setText(text);
        return Mapper.chat(chat.save(m));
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

    @PostMapping("/notifications/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllRead(@AuthenticationPrincipal AuthUser me) {
        notifications.markAllRead(me.id());
    }
}
