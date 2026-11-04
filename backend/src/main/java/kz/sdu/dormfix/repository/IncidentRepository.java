package kz.sdu.dormfix.repository;

import kz.sdu.dormfix.domain.Incident;
import kz.sdu.dormfix.domain.IncidentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IncidentRepository extends JpaRepository<Incident, Long> {

    List<Incident> findAllByOrderByCreatedAtDesc();

    /** Incidents that are not resolved yet, newest first. */
    List<Incident> findByStatusNotOrderByCreatedAtDesc(IncidentStatus status);
}
