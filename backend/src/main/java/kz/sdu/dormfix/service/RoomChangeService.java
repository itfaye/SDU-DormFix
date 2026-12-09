package kz.sdu.dormfix.service;

import kz.sdu.dormfix.config.AuthUser;
import kz.sdu.dormfix.domain.RoomChangeRequest;
import kz.sdu.dormfix.domain.RoomChangeRequest.Status;
import kz.sdu.dormfix.domain.User;
import kz.sdu.dormfix.dto.Dtos.RoomChangeDto;
import kz.sdu.dormfix.dto.Dtos.RoomChangeInput;
import kz.sdu.dormfix.exception.ApiException;
import kz.sdu.dormfix.repository.RoomChangeRequestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/** A student asks to move; the dormitory office approves or declines. Men may only ask for C and D, women for A and B. */
@Service
@Transactional
public class RoomChangeService {

    private final RoomChangeRequestRepository repo;
    private final UserService users;
    private final NotificationService notifications;

    public RoomChangeService(RoomChangeRequestRepository repo, UserService users, NotificationService notifications) {
        this.repo = repo;
        this.users = users;
        this.notifications = notifications;
    }

    @Transactional(readOnly = true)
    public List<RoomChangeDto> mine(AuthUser me) {
        return repo.findTop10ByStudent_IdOrderByIdDesc(me.id()).stream().map(RoomChangeService::dto).toList();
    }

    public RoomChangeDto create(AuthUser me, RoomChangeInput in) {
        User u = users.get(me.id());
        if (!me.isStudent()) throw ApiException.forbidden("Only students can ask to change their room");
        if (u.getDorm() == null || u.getDorm().isBlank()) {
            throw ApiException.badRequest("Set your dorm and room in the profile first");
        }
        String dorm = Locations.dormFor(Locations.genderOf(u), in.dorm());
        String room = Locations.livingRoom(in.room());
        if (dorm.equals(u.getDorm()) && room.equals(u.getRoom())) {
            throw ApiException.badRequest("This is already your room").forField("room");
        }
        if (repo.findFirstByStudent_IdAndStatus(u.getId(), Status.PENDING).isPresent()) {
            throw ApiException.conflict("You already have a room change waiting for the dormitory office");
        }
        RoomChangeRequest r = new RoomChangeRequest();
        r.setStudent(u);
        r.setFromDorm(u.getDorm());
        r.setFromRoom(u.getRoom());
        r.setToDorm(dorm);
        r.setToRoom(room);
        r = repo.save(r);
        notifications.notifyAdmins("Room change request",
                u.getFullName() + ": " + u.getDorm() + "-" + u.getRoom() + " → " + dorm + "-" + room, null);
        return dto(r);
    }

    public void cancel(AuthUser me, Long id) {
        RoomChangeRequest r = repo.findById(id).orElseThrow(() -> ApiException.notFound("Room change"));
        if (!r.getStudent().getId().equals(me.id())) throw ApiException.notFound("Room change");
        if (r.getStatus() != Status.PENDING) throw ApiException.badRequest("This request has already been decided");
        r.setStatus(Status.CANCELLED);
        r.setDecidedAt(Instant.now());
    }

    @Transactional(readOnly = true)
    public List<RoomChangeDto> all() {
        return repo.findTop200ByOrderByIdDesc().stream().map(RoomChangeService::dto).toList();
    }

    public RoomChangeDto decide(Long id, boolean approve) {
        RoomChangeRequest r = repo.findById(id).orElseThrow(() -> ApiException.notFound("Room change"));
        if (r.getStatus() != Status.PENDING) throw ApiException.badRequest("This request has already been decided");
        User s = r.getStudent();
        if (approve) {
            Locations.dormFor(Locations.genderOf(s), r.getToDorm()); // the rule is checked again at the moment of approval
            if (s.getGender() == null) s.setGender(Locations.genderOf(s));
            s.setDorm(r.getToDorm());
            s.setRoom(r.getToRoom());
        }
        r.setStatus(approve ? Status.APPROVED : Status.REJECTED);
        r.setDecidedAt(Instant.now());
        notifications.notify(s, approve ? "Room change approved" : "Room change declined",
                approve ? "You now live in " + r.getToDorm() + "-" + r.getToRoom() + "."
                        : "The dormitory office declined the move to " + r.getToDorm() + "-" + r.getToRoom() + ".", null);
        return dto(r);
    }

    static RoomChangeDto dto(RoomChangeRequest r) {
        return new RoomChangeDto(r.getId(), r.getStudent().getId(), r.getStudent().getFullName(), r.getFromDorm(),
                r.getFromRoom(), r.getToDorm(), r.getToRoom(), r.getStatus().name(), r.getCreatedAt(), r.getDecidedAt());
    }
}
