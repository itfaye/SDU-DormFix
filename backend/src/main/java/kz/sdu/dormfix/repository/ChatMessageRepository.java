package kz.sdu.dormfix.repository;

import kz.sdu.dormfix.domain.ChatMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    List<ChatMessage> findTop200ByOrderByIdDesc();

    List<ChatMessage> findByIdGreaterThanOrderByIdAsc(Long id);
}
