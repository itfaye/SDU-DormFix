package kz.sdu.dormfix.repository;

import kz.sdu.dormfix.domain.ModerationEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ModerationEventRepository extends JpaRepository<ModerationEvent, Long> {

    List<ModerationEvent> findTop100ByOrderByIdDesc();

    long countByUser_Id(Long userId);
}
