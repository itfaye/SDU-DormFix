package kz.sdu.dormfix.domain;

public enum Category {
    PLUMBING("Plumbing"),
    ELECTRICITY("Electricity"),
    WIFI("Wi-Fi"),
    FURNITURE("Furniture"),
    HEATING("Heating"),
    CLEANING("Cleaning"),
    DOORS("Doors & locks"),
    OTHER("Other");

    private final String label;

    Category(String label) { this.label = label; }

    public String getLabel() { return label; }
}
