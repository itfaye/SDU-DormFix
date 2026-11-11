package kz.sdu.dormfix.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** A comment or a status change shown in the request's history. */
@Entity
@Table(name = "request_updates")
@Getter
@Setter
@NoArgsConstructor
public class RequestUpdate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id")
    private MaintenanceRequest request;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id")
    private User author;

    @Column(nullable = false, length = 2000)
    private String text;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UpdateType type;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "update_photos", joinColumns = @JoinColumn(name = "update_id"))
    @OrderColumn(name = "position")
    @Column(name = "url", length = 300)
    private List<String> photoUrls = new ArrayList<>();

    /** For a status change: the status the request moved to. Drives the dated progress timeline. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private RequestStatus toStatus;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();
}
