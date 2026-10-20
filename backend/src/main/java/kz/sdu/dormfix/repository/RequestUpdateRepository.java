package kz.sdu.dormfix.repository;

import kz.sdu.dormfix.domain.RequestUpdate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RequestUpdateRepository extends JpaRepository<RequestUpdate, Long> {

    List<RequestUpdate> findByRequest_IdOrderByCreatedAtAsc(Long requestId);
}
