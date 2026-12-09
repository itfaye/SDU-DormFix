package kz.sdu.dormfix.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** A student's wish to move to another room; the dormitory office approves or declines it. */
@Entity
@Table(name = "room_change_requests")
@Getter
@Setter
@NoArgsConstructor
public class RoomChangeRequest {

    public enum Status { PENDING, APPROVED, REJECTED, CANCELLED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "student_id")
    private User student;

    @Column(length = 10)
    private String fromDorm;

    @Column(length = 20)
    private String fromRoom;

    @Column(nullable = false, length = 10)
    private String toDorm;

    @Column(nullable = false, length = 20)
    private String toRoom;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.PENDING;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    private Instant decidedAt;
}
