package kz.sdu.dormfix.repository;

import kz.sdu.dormfix.domain.WorkerBlock;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface WorkerBlockRepository extends JpaRepository<WorkerBlock, Long> {

    List<WorkerBlock> findByDateBetween(LocalDate from, LocalDate to);

    List<WorkerBlock> findByWorker_IdAndDateBetween(Long workerId, LocalDate from, LocalDate to);

    boolean existsByWorker_IdAndDateAndHour(Long workerId, LocalDate date, int hour);

    Optional<WorkerBlock> findByWorker_IdAndDateAndHour(Long workerId, LocalDate date, int hour);
}
