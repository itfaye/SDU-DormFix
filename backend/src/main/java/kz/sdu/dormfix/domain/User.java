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

    /** Students only. Decides which blocks may be chosen (women A and B, men C and D). Older accounts: see Locations. */
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Gender gender;

    /** Workers only, e.g. "Plumber". */
    @Column(length = 60)
    private String specialty;

    /** Workers only: categories this worker can be booked for. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "worker_categories", joinColumns = @JoinColumn(name = "user_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "category", length = 30)
    private Set<Category> categories = new HashSet<>();

    /**
     * False for a self-registered student who has not yet opened the confirmation link; such an account cannot sign in.
     * Accounts that existed before this check, office accounts and SDU ID accounts are confirmed.
     */
    @Column(nullable = false, columnDefinition = "boolean not null default true")
    private boolean emailVerified = true;

    /** Raised when the password is reset; tokens issued before that carry the old number and stop working. */
    @Column(nullable = false, columnDefinition = "integer not null default 0")
    private int tokenVersion = 0;

    /** Optional contact number; the assigned worker and the administrators see it on the request. */
    @Column(length = 20)
    private String phone;

    /** Workers only: false = not offered for booking (holiday, sick leave); administrators can still assign manually. */
    @Column(nullable = false, columnDefinition = "boolean not null default true")
    private boolean available = true;

    /** A deactivated student can no longer sign in, but the request history is kept. */
    @Column(nullable = false, columnDefinition = "boolean not null default true")
    private boolean active = true;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();
}
