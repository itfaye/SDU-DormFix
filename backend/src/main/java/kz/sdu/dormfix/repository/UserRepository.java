package kz.sdu.dormfix.repository;

import kz.sdu.dormfix.domain.Role;
import kz.sdu.dormfix.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    /** What every request needs to know to decide whether its token may still be used. */
    interface AuthState {
        Boolean getActive();

        Integer getTokenVersion();
    }

    Optional<AuthState> findAuthStateById(Long id);

    Optional<User> findBySduId(String sduId);

    List<User> findByRoleOrderByFullNameAsc(Role role);
}
