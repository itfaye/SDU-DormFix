package kz.sdu.dormfix.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** A message that was refused by chat moderation. Kept so the dormitory office can see who wrote what. */
@Entity
@Table(name = "moderation_events")
@Getter
@Setter
@NoArgsConstructor
public class ModerationEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    /** CHAT (dorm chat), DIRECT (private chat) or COMMENT (comment on a request). */
    @Column(nullable = false, length = 20)
    private String channel;

    @Column(nullable = false, length = 2000)
    private String text;

    /** "filter" (word list) or "ai: insult" etc. */
    @Column(nullable = false, length = 80)
    private String reason;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();
}
