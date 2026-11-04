package kz.sdu.dormfix.repository;

import kz.sdu.dormfix.domain.Role;
import kz.sdu.dormfix.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    /** Used on every request to stop sessions of deactivated accounts. */
    boolean existsByIdAndActiveFalse(Long id);

    Optional<User> findBySduId(String sduId);

    List<User> findByRoleOrderByFullNameAsc(Role role);
}
