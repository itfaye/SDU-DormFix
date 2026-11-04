package kz.sdu.dormfix.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

/** A student, a maintenance worker or a dormitory administrator. */
@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String fullName;

    @Column(nullable = false, unique = true, length = 120)
    private String email;

    @Column(unique = true, length = 20)
    private String sduId;

    @Column(nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    /** Students only. */
    @Column(length = 10)
    private String dorm;

    /** Students only. */
    @Column(length = 20)
    private String room;

    /** Workers only, e.g. "Plumber". */
    @Column(length = 60)
    private String specialty;

    /** Workers only: categories this worker can be booked for. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "worker_categories", joinColumns = @JoinColumn(name = "user_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "category", length = 30)
    private Set<Category> categories = new HashSet<>();

    /** A deactivated student can no longer sign in, but the request history is kept. */
    @Column(nullable = false, columnDefinition = "boolean not null default true")
    private boolean active = true;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();
}
