package kz.sdu.dormfix.repository;

import kz.sdu.dormfix.domain.MaintenanceRequest;
import kz.sdu.dormfix.domain.RequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface MaintenanceRequestRepository extends JpaRepository<MaintenanceRequest, Long> {

    List<MaintenanceRequest> findAllByOrderByCreatedAtDesc();

    List<MaintenanceRequest> findByReporter_IdOrderByCreatedAtDesc(Long reporterId);

    List<MaintenanceRequest> findByWorker_IdOrderByCreatedAtDesc(Long workerId);

    List<MaintenanceRequest> findByWorker_IdAndVisitDate(Long workerId, LocalDate visitDate);

    List<MaintenanceRequest> findByVisitDateBetween(LocalDate from, LocalDate to);

    List<MaintenanceRequest> findByCreatedAtGreaterThanEqual(Instant since);

    List<MaintenanceRequest> findByIncidentIsNullAndStatusIn(Collection<RequestStatus> statuses);

    boolean existsByWorker_IdAndVisitDateAndVisitHourAndIdNot(Long workerId, LocalDate date, Integer hour, Long id);

    boolean existsByWorker_IdAndVisitDateAndVisitHour(Long workerId, LocalDate date, Integer hour);

    List<MaintenanceRequest> findByWorker_IdAndVisitDateBetweenOrderByVisitDateAscVisitHourAsc(Long workerId, LocalDate from, LocalDate to);

    List<MaintenanceRequest> findByWorker_IdAndVisitDateIsNullAndStatusIn(Long workerId, Collection<RequestStatus> statuses);

    List<MaintenanceRequest> findByVisitDateAndVisitHourAndVisitRemindedFalseAndStatusIn(LocalDate date, Integer hour, Collection<RequestStatus> statuses);
}
