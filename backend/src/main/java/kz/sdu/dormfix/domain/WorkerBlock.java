package kz.sdu.dormfix.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/** One hour in which a worker can't be booked (sick day, training, day off). Set by administrators. */
@Entity
@Table(name = "worker_blocks",
        uniqueConstraints = @UniqueConstraint(name = "uk_worker_block", columnNames = {"worker_id", "block_date", "block_hour"}))
@Getter
@Setter
@NoArgsConstructor
public class WorkerBlock {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "worker_id")
    private User worker;

    @Column(name = "block_date", nullable = false)
    private LocalDate date;

    /** Start hour of the blocked slot, as in {@code BookingRules.HOURS}. */
    @Column(name = "block_hour", nullable = false)
    private int hour;

    public WorkerBlock(User worker, LocalDate date, int hour) {
        this.worker = worker;
        this.date = date;
        this.hour = hour;
    }
}
