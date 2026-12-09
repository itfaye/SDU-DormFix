package kz.sdu.dormfix.repository;

import kz.sdu.dormfix.domain.RoomChangeRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RoomChangeRequestRepository extends JpaRepository<RoomChangeRequest, Long> {

    List<RoomChangeRequest> findTop10ByStudent_IdOrderByIdDesc(Long studentId);

    Optional<RoomChangeRequest> findFirstByStudent_IdAndStatus(Long studentId, RoomChangeRequest.Status status);

    List<RoomChangeRequest> findTop200ByOrderByIdDesc();
}
