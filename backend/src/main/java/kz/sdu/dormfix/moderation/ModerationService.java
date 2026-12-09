package kz.sdu.dormfix.moderation;

import kz.sdu.dormfix.domain.ModerationEvent;
import kz.sdu.dormfix.domain.Role;
import kz.sdu.dormfix.domain.User;
import kz.sdu.dormfix.dto.Dtos.ModerationEventDto;
import kz.sdu.dormfix.exception.ApiException;
import kz.sdu.dormfix.repository.ModerationEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Keeps the chats clean. Two levels, cheapest first:
 * <ol>
 *   <li>the word filter ({@link ProfanityFilter}) - instant, free, works offline;</li>
 *   <li>an AI check ({@link AiClassifier}) for what the word list cannot see: insults without obscene words,
 *       disguised or misspelled words. It runs only for messages the filter let through, and only when an
 *       API key is configured.</li>
 * </ol>
 * A refused message is not saved or sent; the author gets an error, and the refusal is recorded for the
 * dormitory office.
 */
@Service
public class ModerationService {

    public enum Channel { CHAT, DIRECT, COMMENT }

    public static final String REFUSAL =
            "Message not sent: it breaks the chat rules. Please avoid obscene or offensive language.";

    private static final Logger log = LoggerFactory.getLogger(ModerationService.class);

    private final AiClassifier ai;
    private final ModerationLog moderationLog;
    private final ModerationEventRepository events;
    private final boolean enabled;

    public ModerationService(AiClassifier ai, ModerationLog moderationLog, ModerationEventRepository events,
                             @Value("${app.moderation.enabled:true}") boolean enabled) {
        this.ai = ai;
        this.moderationLog = moderationLog;
        this.events = events;
        this.enabled = enabled;
    }

    /** Lets the text through, or throws a 400 and records the refusal. */
    public void check(Long userId, Channel channel, String text) {
        if (!enabled || text == null || text.isBlank()) return;

        String reason = null;
        if (ProfanityFilter.find(text).isPresent()) {
            reason = "word filter";
        } else if (ai.available()) {
            Optional<String> verdict;
            try {
                verdict = ai.blockReason(text);
            } catch (RuntimeException e) {
                // The word filter has already looked at the text; an AI outage must not stop the chat.
                log.warn("AI moderation failed, message allowed: {}", e.toString());
                verdict = Optional.empty();
            }
            if (verdict.isPresent()) reason = "AI: " + verdict.get();
        }
        if (reason == null) return;

        try {
            moderationLog.record(userId, channel, text, reason);
        } catch (RuntimeException e) {
            // The record is only for the office; failing to write it must not let the message through.
            log.warn("Could not record a moderation event: {}", e.toString());
        }
        throw ApiException.badRequest(REFUSAL).forField("text");
    }

    /** The latest refused messages, newest first (for administrators). */
    @Transactional(readOnly = true)
    public List<ModerationEventDto> recent() {
        return events.findTop100ByOrderByIdDesc().stream().map(ModerationService::toDto).toList();
    }

    /** Deletes chosen entries of the log, or all of them. Returns how many were removed. */
    @Transactional
    public int delete(List<Long> ids, boolean all) {
        if (all) {
            int n = (int) events.count();
            events.deleteAllInBatch();
            return n;
        }
        List<ModerationEvent> found = events.findAllById(ids == null ? List.of() : ids);
        events.deleteAll(found);
        return found.size();
    }

    private static ModerationEventDto toDto(ModerationEvent e) {
        User u = e.getUser();
        String room = u.getRole() == Role.STUDENT && u.getDorm() != null ? u.getDorm() + "-" + u.getRoom() : null;
        return new ModerationEventDto(e.getId(), u.getId(), u.getFullName(), u.getRole(), room,
                e.getChannel(), e.getText(), e.getReason(), e.getCreatedAt());
    }
}
