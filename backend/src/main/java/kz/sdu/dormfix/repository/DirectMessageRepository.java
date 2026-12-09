package kz.sdu.dormfix.repository;

import kz.sdu.dormfix.domain.DirectMessage;
import kz.sdu.dormfix.domain.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface DirectMessageRepository extends JpaRepository<DirectMessage, Long> {

    List<DirectMessage> findTop200ByStudent_IdOrderByIdDesc(Long studentId);

    long countByStudent_Id(Long studentId);

    void deleteByStudent_Id(Long studentId);

    /** Unread messages written by {@code senderRole} in one student's conversation. */
    long countByStudent_IdAndSender_RoleAndReadAtIsNull(Long studentId, Role senderRole);

    /** Unread messages written by {@code senderRole} in all conversations. */
    long countBySender_RoleAndReadAtIsNull(Role senderRole);

    /** The newest message of every conversation, newest conversation first. */
    @Query("select m from DirectMessage m where m.id in (select max(x.id) from DirectMessage x group by x.student.id) order by m.id desc")
    List<DirectMessage> latestPerConversation();

    /** Unread messages per student (conversation id, count) written by {@code senderRole}. */
    @Query("select m.student.id, count(m) from DirectMessage m where m.sender.role = :role and m.readAt is null group by m.student.id")
    List<Object[]> unreadPerConversation(@Param("role") Role role);

    /** Marks as read what the other side wrote: the reader opened the conversation. */
    @Modifying(clearAutomatically = true)
    @Query("update DirectMessage m set m.readAt = :now where m.student.id = :studentId and m.readAt is null "
            + "and m.sender.id in (select u.id from User u where u.role = :senderRole)")
    int markRead(@Param("studentId") Long studentId, @Param("senderRole") Role senderRole, @Param("now") Instant now);

    /** A request is being deleted: keep the messages, drop only the link to it. */
    @Modifying(clearAutomatically = true)
    @Query("update DirectMessage m set m.request = null where m.request.id = :requestId")
    void detachRequest(@Param("requestId") Long requestId);
}
