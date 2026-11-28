package campus_lostlink.enums;

/**
 * Enum representing the type of campus item report.
 */
public enum ReportType {
    LOST("Lost"),
    FOUND("Found");

    private final String displayName;

    ReportType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static ReportType fromString(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Report type is required (Lost or Found).");
        }
        String normalized = value.trim().toUpperCase();
        return switch (normalized) {
            case "LOST" -> LOST;
            case "FOUND" -> FOUND;
            default -> throw new IllegalArgumentException(
                    "Invalid report type: '" + value + "'. Allowed values: Lost, Found.");
        };
    }
}
