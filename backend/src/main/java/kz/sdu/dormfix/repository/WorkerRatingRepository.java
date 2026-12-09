package kz.sdu.dormfix.repository;

import kz.sdu.dormfix.domain.WorkerRating;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface WorkerRatingRepository extends JpaRepository<WorkerRating, Long> {

    List<WorkerRating> findByCreatedAtGreaterThanEqual(Instant since);

    boolean existsByRequestId(Long requestId);

    void deleteByRequestId(Long requestId);
}
