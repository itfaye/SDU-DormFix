package kz.sdu.dormfix.moderation;

import kz.sdu.dormfix.domain.ModerationEvent;
import kz.sdu.dormfix.repository.ModerationEventRepository;
import kz.sdu.dormfix.repository.UserRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes the record of a refused message in its own transaction. The refused request ends with an error,
 * which would roll back the caller's transaction and the record with it.
 */
@Component
public class ModerationLog {

    private final ModerationEventRepository events;
    private final UserRepository users;

    public ModerationLog(ModerationEventRepository events, UserRepository users) {
        this.events = events;
        this.users = users;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(Long userId, ModerationService.Channel channel, String text, String reason) {
        ModerationEvent e = new ModerationEvent();
        e.setUser(users.getReferenceById(userId));
        e.setChannel(channel.name());
        e.setText(text.length() > 2000 ? text.substring(0, 2000) : text);
        e.setReason(reason);
        events.save(e);
    }
}
