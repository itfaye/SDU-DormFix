package kz.sdu.dormfix.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * A private message between one student and the dormitory administration (US29).
 * <p>
 * Every student has exactly one conversation with the dormitory office, identified by {@code student}.
 * The {@code sender} is either that student or any administrator, so all administrators share one inbox.
 */
@Entity
@Table(name = "direct_messages", indexes = @Index(name = "idx_direct_messages_student", columnList = "student_id, id"))
@Getter
@Setter
@NoArgsConstructor
public class DirectMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The student this conversation belongs to. */
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "student_id")
    private User student;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "sender_id")
    private User sender;

    @Column(nullable = false, length = 1000)
    private String text;

    /** Optional: the maintenance request this message is about. It always belongs to {@code student}. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "request_id")
    private MaintenanceRequest request;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    /** When the other side opened the conversation; null while the message is unread. */
    private Instant readAt;
}
