package kz.sdu.dormfix.web;

import jakarta.validation.Valid;
import kz.sdu.dormfix.config.AuthUser;
import kz.sdu.dormfix.dto.Dtos.*;
import kz.sdu.dormfix.service.MessageService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Private chat between students and the dormitory office (US29). The shared dorm chat lives in CommunityController. */
@RestController
@RequestMapping("/api/messages")
public class MessageController {

    private final MessageService service;

    public MessageController(MessageService service) {
        this.service = service;
    }

    /** One conversation for a student, the whole inbox for an administrator. Does not mark anything as read. */
    @GetMapping("/conversations")
    public List<ConversationDto> conversations(@AuthenticationPrincipal AuthUser me) {
        return service.conversations(me);
    }

    /** Opens a conversation (and marks the other side's messages as read). Students get their own. */
    @GetMapping("/thread")
    public ThreadDto thread(@AuthenticationPrincipal AuthUser me, @RequestParam(required = false) Long studentId) {
        return service.thread(me, studentId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DirectMessageDto send(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody SendDirectMessage dto) {
        return service.send(me, dto);
    }

    /** Administrators: delete chosen messages of a conversation, or all of it. */
    @PostMapping("/delete")
    public DeletedDto delete(@AuthenticationPrincipal AuthUser me, @RequestBody ClearRequest dto) {
        return service.delete(me, dto);
    }

    @GetMapping("/unread-count")
    public UnreadCount unread(@AuthenticationPrincipal AuthUser me) {
        return new UnreadCount(service.unread(me));
    }
}
