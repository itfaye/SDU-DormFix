package kz.sdu.dormfix.web;

import jakarta.validation.Valid;
import kz.sdu.dormfix.config.AuthUser;
import kz.sdu.dormfix.dto.Dtos.*;
import kz.sdu.dormfix.service.RequestService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/requests")
public class RequestController {

    private final RequestService service;

    public RequestController(RequestService service) {
        this.service = service;
    }

    @GetMapping
    public List<RequestDto> list(@AuthenticationPrincipal AuthUser me) {
        return service.list(me);
    }

    @GetMapping("/{id}")
    public RequestDto get(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return service.get(me, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RequestDto create(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody CreateRequest dto) {
        return service.create(me, dto);
    }

    @PatchMapping("/{id}/status")
    public RequestDto changeStatus(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                   @Valid @RequestBody StatusChange dto) {
        return service.changeStatus(me, id, dto.status(), dto.note(), dto.photoUrls());
    }

    @PostMapping("/{id}/confirm")
    public RequestDto confirm(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                              @Valid @RequestBody Confirm dto) {
        return service.confirm(me, id, dto.rating(), dto.feedback());
    }

    @PutMapping("/{id}/assignment")
    @PreAuthorize("hasRole('ADMIN')")
    public RequestDto assign(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                             @Valid @RequestBody Assignment dto) {
        return service.assign(me, id, dto);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        service.delete(me, id);
    }

    /** Administrators: delete finished requests for good (by ids, or by age), or only count them with dryRun. */
    @PostMapping("/purge")
    public PurgeResult purge(@AuthenticationPrincipal AuthUser me, @RequestBody Purge dto) {
        return service.purge(me, dto);
    }

    @GetMapping("/{id}/updates")
    public List<UpdateDto> updates(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return service.updates(me, id);
    }

    @PostMapping("/{id}/updates")
    @ResponseStatus(HttpStatus.CREATED)
    public UpdateDto comment(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                         @Valid @RequestBody Comment dto) {
        return service.comment(me, id, dto.text(), dto.photoUrls());
    }
}
