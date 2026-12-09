package kz.sdu.dormfix.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * A repair request created by a student.
 * The unique constraint guarantees a worker can't be booked twice for the same hour.
 */
@Entity
@Table(name = "maintenance_requests",
        uniqueConstraints = @UniqueConstraint(name = "uk_worker_slot",
                columnNames = {"worker_id", "visit_date", "visit_hour"}))
@Getter
@Setter
@NoArgsConstructor
public class MaintenanceRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(length = 2000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Category category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Priority priority = Priority.MEDIUM;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RequestStatus status = RequestStatus.NEW;

    @Column(nullable = false, length = 10)
    private String dorm;

    @Column(nullable = false, length = 20)
    private String room;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reporter_id")
    private User reporter;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "worker_id")
    private User worker;

    /** Booked visit: date + start hour (e.g. 14 = 14:00-15:00). */
    @Column(name = "visit_date")
    private LocalDate visitDate;

    @Column(name = "visit_hour")
    private Integer visitHour;

    /** The worker has already been reminded about this visit (reset whenever the time or worker changes). */
    @Column(name = "visit_reminded", nullable = false, columnDefinition = "boolean default false")
    private boolean visitReminded;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "incident_id")
    private Incident incident;

    /** 1-5 stars, set when the student confirms the repair. */
    private Integer rating;

    /** What the student wrote when rating the repair (optional). */
    @Column(length = 500)
    private String ratingFeedback;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "request_photos", joinColumns = @JoinColumn(name = "request_id"))
    @OrderColumn(name = "position")
    @Column(name = "url", length = 300)
    private List<String> photoUrls = new ArrayList<>();

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    private Instant completedAt;

    @OneToMany(mappedBy = "request", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("createdAt ASC")
    private List<RequestUpdate> updates = new ArrayList<>();

    public void clearVisit() {
        this.visitDate = null;
        this.visitHour = null;
        this.visitReminded = false;
    }

    public boolean hasVisit() {
        return visitDate != null && visitHour != null;
    }

    public void touch() {
        this.updatedAt = Instant.now();
    }
}
