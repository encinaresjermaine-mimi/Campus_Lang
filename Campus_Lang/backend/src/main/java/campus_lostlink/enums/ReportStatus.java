package campus_lostlink.enums;

/**
 * Enum representing the lifecycle status of a lost-or-found report.
 *
 * Supports:
 * - OPEN (Active / currently open on the noticeboard)
 * - CLAIMED (Claim in progress / claimed at handover desk)
 * - RESOLVED (Returned / reunited with owner)
 */
public enum ReportStatus {
    OPEN,
    CLAIMED,
    RESOLVED;

    /**
     * Parses and validates a status string from client requests.
     * Accepts "ACTIVE" as an alias for "OPEN" and "RETURNED" as an alias for "RESOLVED".
     */
    public static ReportStatus fromString(String value) {
        if (value == null || value.isBlank()) {
            return OPEN;
        }
        String normalized = value.trim().toUpperCase();
        return switch (normalized) {
            case "OPEN", "ACTIVE" -> OPEN;
            case "CLAIMED" -> CLAIMED;
            case "RESOLVED", "RETURNED" -> RESOLVED;
            default -> throw new IllegalArgumentException(
                    "Invalid report status: '" + value + "'. Allowed values: OPEN (Active), CLAIMED, RESOLVED.");
        };
    }
}
