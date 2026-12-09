package kz.sdu.dormfix.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Several requests that share one cause, e.g. a Wi-Fi outage on one floor. */
@Entity
@Table(name = "incidents")
@Getter
@Setter
@NoArgsConstructor
public class Incident {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String code;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(nullable = false, length = 120)
    private String location;

    @Column(length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Priority priority = Priority.HIGH;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private IncidentStatus status = IncidentStatus.OPEN;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "worker_id")
    private User worker;

    @OneToMany(mappedBy = "incident")
    @OrderBy("createdAt DESC")
    private List<MaintenanceRequest> requests = new ArrayList<>();

    /** Students who reported "the same problem" without sending a request of their own (US26). */
    @OneToMany(mappedBy = "incident")
    @OrderBy("createdAt ASC")
    private List<IncidentReport> sameProblemReports = new ArrayList<>();

    /** Created by the system from duplicate reports rather than by an administrator. */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean auto;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    private Instant resolvedAt;
}
