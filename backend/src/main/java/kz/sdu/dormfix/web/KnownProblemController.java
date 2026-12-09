package kz.sdu.dormfix.web;

import kz.sdu.dormfix.config.AuthUser;
import kz.sdu.dormfix.dto.Dtos.KnownProblemDto;
import kz.sdu.dormfix.service.KnownProblemService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** What a student may see and do about incidents (US26). The full incident data stays admin-only. */
@RestController
@RequestMapping("/api/known-problems")
public class KnownProblemController {

    private final KnownProblemService service;

    public KnownProblemController(KnownProblemService service) {
        this.service = service;
    }

    /** Unresolved problems in the student's dormitory. */
    @GetMapping
    public List<KnownProblemDto> list(@AuthenticationPrincipal AuthUser me) {
        return service.list(me);
    }

    /** Possible duplicates of what the student is about to report (query: the category being chosen). */
    @GetMapping("/similar")
    public List<KnownProblemDto> similar(@AuthenticationPrincipal AuthUser me, @RequestParam(required = false) kz.sdu.dormfix.domain.Category category) {
        return service.similar(me, category);
    }

    /** "I have this problem too" on a neighbour's single report. */
    @PostMapping("/requests/{id}/same")
    public KnownProblemDto reportSameRequest(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return service.reportSameRequest(me, id);
    }

    /** "I have this problem too": link the student to the incident without sending a new request. */
    @PostMapping("/{id}/same")
    public KnownProblemDto reportSame(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return service.reportSame(me, id);
    }
}
