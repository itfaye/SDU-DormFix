package kz.sdu.dormfix.service;

import kz.sdu.dormfix.domain.Role;
import kz.sdu.dormfix.domain.User;
import kz.sdu.dormfix.exception.ApiException;
import kz.sdu.dormfix.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class UserService {

    private final UserRepository users;

    public UserService(UserRepository users) {
        this.users = users;
    }

    public User get(Long id) {
        return users.findById(id).orElseThrow(() -> ApiException.notFound("User"));
    }

    public User getWorker(Long id) {
        User u = get(id);
        if (u.getRole() != Role.WORKER) throw ApiException.badRequest("Selected user is not a maintenance worker");
        return u;
    }

    public List<User> workers() {
        return users.findByRoleOrderByFullNameAsc(Role.WORKER);
    }

    public List<User> admins() {
        return users.findByRoleOrderByFullNameAsc(Role.ADMIN);
    }

    public List<User> students() {
        return users.findByRoleOrderByFullNameAsc(Role.STUDENT);
    }
}
