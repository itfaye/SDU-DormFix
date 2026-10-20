package kz.sdu.dormfix.web;

import jakarta.validation.Valid;
import kz.sdu.dormfix.config.AuthUser;
import kz.sdu.dormfix.dto.Dtos.*;
import kz.sdu.dormfix.service.IncidentService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/incidents")
@PreAuthorize("hasRole('ADMIN')")
public class IncidentController {

    private final IncidentService service;

    public IncidentController(IncidentService service) {
        this.service = service;
    }

    @GetMapping
    public List<IncidentDto> list() {
        return service.list();
    }

    @GetMapping("/candidates")
    public List<RequestDto> candidates() {
        return service.linkCandidates();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public IncidentDto create(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody CreateIncident dto) {
        return service.create(me, dto);
    }

    @PatchMapping("/{id}/status")
    public IncidentDto changeStatus(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                    @Valid @RequestBody IncidentStatusChange dto) {
        return service.changeStatus(me, id, dto.status());
    }

    @PutMapping("/{id}/worker")
    public IncidentDto changeWorker(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                    @Valid @RequestBody WorkerChange dto) {
        return service.changeWorker(me, id, dto.workerId());
    }

    @PostMapping("/{id}/requests/{requestId}")
    public IncidentDto link(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @PathVariable Long requestId) {
        return service.link(me, id, requestId);
    }

    @DeleteMapping("/{id}/requests/{requestId}")
    public IncidentDto unlink(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @PathVariable Long requestId) {
        return service.unlink(me, id, requestId);
    }
}
