package kz.sdu.dormfix.repository;

import kz.sdu.dormfix.domain.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    List<Notification> findTop100ByRecipient_IdOrderByCreatedAtDesc(Long recipientId);

    long countByRecipient_IdAndReadFalse(Long recipientId);

    @Modifying
    @Query("update Notification n set n.read = true where n.recipient.id = :userId and n.read = false")
    int markAllRead(@Param("userId") Long userId);

    @Modifying(clearAutomatically = true)
    @Query("delete from Notification n where n.recipient.id = :userId")
    int deleteAllOf(@Param("userId") Long userId);

    @Modifying(clearAutomatically = true)
    @Query("delete from Notification n where n.recipient.id = :userId and n.id in :ids")
    int deleteOf(@Param("userId") Long userId, @Param("ids") java.util.Collection<Long> ids);

    @Modifying
    @Query("delete from Notification n where n.requestId = :requestId")
    void deleteByRequestId(@Param("requestId") Long requestId);
}
