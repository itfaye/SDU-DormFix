package kz.sdu.dormfix.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * A student who said "I have the same problem" about an existing incident (US26).
 * It links the student to the incident without creating another maintenance request.
 * A student can be linked to an incident only once.
 */
@Entity
@Table(name = "incident_reports",
        uniqueConstraints = @UniqueConstraint(name = "uk_incident_report_student", columnNames = {"incident_id", "student_id"}))
@Getter
@Setter
@NoArgsConstructor
public class IncidentReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "incident_id")
    private Incident incident;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "student_id")
    private User student;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();
}
