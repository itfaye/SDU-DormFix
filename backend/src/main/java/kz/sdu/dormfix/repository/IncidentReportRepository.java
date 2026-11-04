package kz.sdu.dormfix.repository;

import kz.sdu.dormfix.domain.IncidentReport;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IncidentReportRepository extends JpaRepository<IncidentReport, Long> {

    boolean existsByIncident_IdAndStudent_Id(Long incidentId, Long studentId);
}
