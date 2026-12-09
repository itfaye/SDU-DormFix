package kz.sdu.dormfix.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * A student's rating of a worker, kept for good.
 * <p>
 * It is written when a repair is confirmed and belongs to the worker who really did the job (the one assigned
 * at that moment, so after a replacement it is the new worker). It deliberately has no link to the request:
 * deleting a finished request never changes a worker's rating. {@code requestId} is only a plain number used to
 * withdraw the rating if the student reopens the request.
 */
@Entity
@Table(name = "worker_ratings", indexes = @Index(name = "idx_worker_ratings_worker", columnList = "worker_id"))
@Getter
@Setter
@NoArgsConstructor
public class WorkerRating {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "worker_id")
    private User worker;

    /** Id of the request this came from; the request itself may be deleted later. */
    @Column(unique = true)
    private Long requestId;

    @Column(length = 20)
    private String requestNumber;

    @Column(nullable = false)
    private int rating;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public WorkerRating(User worker, Long requestId, String requestNumber, int rating, Instant createdAt) {
        this.worker = worker;
        this.requestId = requestId;
        this.requestNumber = requestNumber;
        this.rating = rating;
        this.createdAt = createdAt;
    }
}
