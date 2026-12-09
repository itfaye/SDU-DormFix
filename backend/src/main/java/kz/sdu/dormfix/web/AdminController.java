package kz.sdu.dormfix.web;

import jakarta.validation.Valid;
import kz.sdu.dormfix.dto.Dtos.*;
import kz.sdu.dormfix.moderation.ModerationService;
import kz.sdu.dormfix.service.AdminService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminService service;
    private final ModerationService moderation;

    public AdminController(AdminService service, ModerationService moderation) {
        this.service = service;
        this.moderation = moderation;
    }

    @GetMapping("/stats")
    public StatsDto stats(@RequestParam(defaultValue = "7") int days) {
        return service.stats(days);
    }

    /** Messages refused by chat moderation, newest first. */
    @GetMapping("/moderation")
    public List<ModerationEventDto> moderation() {
        return moderation.recent();
    }

    @GetMapping("/students")
    public List<StudentDto> students() {
        return service.students();
    }

    @PutMapping("/students/{id}")
    public StudentDto updateStudent(@PathVariable Long id, @Valid @RequestBody UpdateStudent dto) {
        return service.updateStudent(id, dto);
    }

    @GetMapping("/workers")
    public List<WorkerAdminDto> workers() {
        return service.workersForAdmin();
    }

    @PutMapping("/workers/{id}")
    public WorkerAdminDto updateWorker(@PathVariable Long id, @Valid @RequestBody UpdateWorkerRequest dto) {
        return service.updateWorker(id, dto);
    }

    @PostMapping("/workers/{id}/reset-password")
    public NewWorkerDto resetWorkerPassword(@PathVariable Long id) {
        return service.resetWorkerPassword(id);
    }

    @PostMapping("/workers")
    @ResponseStatus(HttpStatus.CREATED)
    public NewWorkerDto createWorker(@Valid @RequestBody CreateWorkerRequest dto) {
        return service.createWorker(dto);
    }

    @GetMapping("/students/export")
    public ResponseEntity<byte[]> exportStudents() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"dormfix-students.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(service.exportStudentsCsv().getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/stats/export")
    public ResponseEntity<byte[]> export(@RequestParam(defaultValue = "30") int days) {
        byte[] body = service.exportCsv(days).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"dormfix-report-" + days + "-days.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(body);
    }
}