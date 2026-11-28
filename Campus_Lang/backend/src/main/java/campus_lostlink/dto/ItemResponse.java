package campus_lostlink.dto;

import campus_lostlink.model.Item;
import java.time.LocalDate;

/**
 * Response DTO representing a serialized item report sent to the frontend.
 */
public class ItemResponse {

    private final Long itemId;
    private final String itemName;
    private final String type;
    private final String category;
    private final String description;
    private final String location;
    private final LocalDate dateReported;
    private final String status;
    private final String imagePath;
    private final String contact;
    private final String reporterName;

    public ItemResponse(Item item) {
        this.itemId = item.getItemId();
        this.itemName = item.getItemName();
        this.type = item.getType();
        this.category = item.getCategory();
        this.description = item.getDescription();
        this.location = item.getLocation();
        this.dateReported = item.getDateReported();
        this.status = item.getStatus();
        this.imagePath = item.getImagePath();
        this.contact = item.getContact();
        this.reporterName = item.getReporterName();
    }

    public Long getItemId() {
        return itemId;
    }

    public String getItemName() {
        return itemName;
    }

    public String getType() {
        return type;
    }

    public String getCategory() {
        return category;
    }

    public String getDescription() {
        return description;
    }

    public String getLocation() {
        return location;
    }

    public LocalDate getDateReported() {
        return dateReported;
    }

    public String getStatus() {
        return status;
    }

    public String getImagePath() {
        return imagePath;
    }

    public String getContact() {
        return contact;
    }

    public String getReporterName() {
        return reporterName;
    }
}
