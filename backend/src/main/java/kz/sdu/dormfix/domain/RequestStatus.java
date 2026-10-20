package kz.sdu.dormfix.domain;

/** New -> Assigned -> In Progress -> Completed -> Confirmed */
public enum RequestStatus {
    NEW("New"),
    ASSIGNED("Assigned"),
    IN_PROGRESS("In Progress"),
    COMPLETED("Completed"),
    CONFIRMED("Confirmed");

    private final String label;

    RequestStatus(String label) { this.label = label; }

    public String getLabel() { return label; }

    public boolean isActive() { return this == NEW || this == ASSIGNED || this == IN_PROGRESS; }

    public boolean isResolved() { return this == COMPLETED || this == CONFIRMED; }
}
