package kz.sdu.dormfix.service;

import kz.sdu.dormfix.domain.*;
import kz.sdu.dormfix.dto.Dtos.*;

import java.util.List;

/** Converts entities to API DTOs. */
public final class Mapper {

    private Mapper() {}

    public static String number(MaintenanceRequest r) {
        return "#" + (1000 + r.getId());
    }

    public static UserDto user(User u) {
        return new UserDto(u.getId(), u.getFullName(), u.getEmail(), u.getRole(),
                u.getDorm(), u.getRoom(), u.getSpecialty(), u.getCategories(), u.getPhone(),
                u.getRole() == Role.STUDENT && Locations.genderOf(u) != null ? Locations.genderOf(u).name() : null);
    }

    public static WorkerDto worker(User u) {
        if (u == null) return null;
        return new WorkerDto(u.getId(), u.getFullName(), u.getSpecialty(), u.getCategories(), u.isAvailable());
    }

    public static RequestDto request(MaintenanceRequest r) {
    Incident i = r.getIncident();
    return new RequestDto(r.getId(), number(r), r.getTitle(), r.getDescription(),
            r.getCategory(), r.getPriority(), r.getStatus(), r.getDorm(), r.getRoom(),
            r.getReporter().getId(), r.getReporter().getFullName(),
            worker(r.getWorker()), r.getVisitDate(), r.getVisitHour(),
            i == null ? null : i.getId(), i == null ? null : i.getCode(), r.getRating(),
            r.getCreatedAt(), r.getUpdatedAt(), r.getCompletedAt(), r.getPhotoUrls(),
            r.getRatingFeedback(), r.getReporter().getPhone());
    }

    public static List<RequestDto> requests(List<MaintenanceRequest> list) {
        return list.stream().map(Mapper::request).toList();
    }

    public static UpdateDto update(RequestUpdate u) {
    return new UpdateDto(u.getId(), u.getText(), u.getType(), u.getAuthor().getId(),
            u.getAuthor().getFullName(), u.getAuthor().getRole(), u.getCreatedAt(), u.getPhotoUrls(), u.getToStatus());
    }

    public static IncidentDto incident(Incident i) {
        return new IncidentDto(i.getId(), i.getCode(), i.getTitle(), i.getLocation(), i.getDescription(),
                i.getPriority(), i.getStatus(), worker(i.getWorker()), requests(i.getRequests()),
                i.getCreatedAt(), i.getUpdatedAt(), i.getResolvedAt(),
                i.getSameProblemReports().stream().map(r -> new SameProblemDto(r.getStudent().getId(),
                        r.getStudent().getFullName(), r.getStudent().getDorm(), r.getStudent().getRoom(),
                        r.getCreatedAt())).toList(), i.isAuto());
    }

    public static ChatMessageDto chat(ChatMessage m) {
        User a = m.getAuthor();
        String room = a.getRole() == Role.STUDENT && a.getDorm() != null ? a.getDorm() + "-" + a.getRoom() : null;
        return new ChatMessageDto(m.getId(), m.getText(), a.getId(), a.getFullName(), a.getRole(), room, m.getCreatedAt(), m.getDorm());
    }

    public static DirectMessageDto direct(DirectMessage m) {
        MaintenanceRequest r = m.getRequest();
        return new DirectMessageDto(m.getId(), m.getText(), m.getSender().getId(), m.getSender().getFullName(),
                m.getSender().getRole(), r == null ? null : r.getId(), r == null ? null : number(r),
                r == null ? null : r.getTitle(), m.getCreatedAt(), m.getReadAt());
    }

    public static NoticeDto notice(Notice n) {
        return new NoticeDto(n.getId(), n.getTitle(), n.getBody(), n.getCreatedAt());
    }

    public static NotificationDto notification(Notification n) {
        return new NotificationDto(n.getId(), n.getTitle(), n.getText(), n.getRequestId(), n.isRead(), n.getCreatedAt());
    }
}
