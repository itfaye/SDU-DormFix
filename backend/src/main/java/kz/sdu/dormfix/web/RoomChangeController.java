package kz.sdu.dormfix.web;

import jakarta.validation.Valid;
import kz.sdu.dormfix.config.AuthUser;
import kz.sdu.dormfix.dto.Dtos.RoomChangeDto;
import kz.sdu.dormfix.dto.Dtos.RoomChangeInput;
import kz.sdu.dormfix.service.RoomChangeService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class RoomChangeController {

    private final RoomChangeService service;

    public RoomChangeController(RoomChangeService service) {
        this.service = service;
    }

    @GetMapping("/room-change")
    @PreAuthorize("hasRole('STUDENT')")
    public List<RoomChangeDto> mine(@AuthenticationPrincipal AuthUser me) {
        return service.mine(me);
    }

    @PostMapping("/room-change")
    @PreAuthorize("hasRole('STUDENT')")
    @ResponseStatus(HttpStatus.CREATED)
    public RoomChangeDto create(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody RoomChangeInput in) {
        return service.create(me, in);
    }

    @DeleteMapping("/room-change/{id}")
    @PreAuthorize("hasRole('STUDENT')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        service.cancel(me, id);
    }

    @GetMapping("/admin/room-changes")
    @PreAuthorize("hasRole('ADMIN')")
    public List<RoomChangeDto> all() {
        return service.all();
    }

    @PostMapping("/admin/room-changes/{id}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public RoomChangeDto approve(@PathVariable Long id) {
        return service.decide(id, true);
    }

    @PostMapping("/admin/room-changes/{id}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public RoomChangeDto reject(@PathVariable Long id) {
        return service.decide(id, false);
    }
}
