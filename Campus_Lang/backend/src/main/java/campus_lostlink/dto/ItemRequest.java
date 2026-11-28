package campus_lostlink.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Request DTO for creating or updating a lost or found item report.
 *
 * Uses Asia/Manila as the date reference so today's Philippine date and past dates
 * are always accepted, and only dates after the current Philippine date are rejected.
 */
public class ItemRequest {

    public static final ZoneId MANILA_ZONE = ZoneId.of("Asia/Manila");

    @Size(max = 20, message = "Report type must not exceed 20 characters.")
    private String type;

    @NotBlank(message = "Item name is required.")
    @Size(max = 255, message = "Item name must not exceed 255 characters.")
    private String itemName;

    @NotBlank(message = "Category is required.")
    @Size(max = 255, message = "Category must not exceed 255 characters.")
    private String category;

    @NotBlank(message = "Description is required.")
    @Size(max = 1000, message = "Description must not exceed 1000 characters.")
    private String description;

    @NotBlank(message = "Location is required.")
    @Size(max = 255, message = "Location must not exceed 255 characters.")
    private String location;

    @NotNull(message = "Report date is required.")
    private LocalDate dateReported;

    @Size(max = 50, message = "Status must not exceed 50 characters.")
    private String status;

    @Size(max = 255, message = "Image path is too long.")
    private String imagePath;

    @NotBlank(message = "Contact instructions are required.")
    @Size(max = 500, message = "Contact instructions must not exceed 500 characters.")
    private String contact;

    @NotBlank(message = "Your name is required.")
    @Size(max = 150, message = "Your name must not exceed 150 characters.")
    @JsonAlias({"yourName", "reporterName", "author"})
    private String postedBy;

    /**
     * Validates that dateReported is on or before the current date in Asia/Manila.
     */
    @JsonIgnore
    @AssertTrue(message = "Report date cannot be in the future.")
    public boolean isDateNotInFuture() {
        if (dateReported == null) {
            return true;
        }
        LocalDate todayInManila = LocalDate.now(MANILA_ZONE);
        return !dateReported.isAfter(todayInManila);
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getItemName() {
        return itemName;
    }

    public void setItemName(String itemName) {
        this.itemName = itemName;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public LocalDate getDateReported() {
        return dateReported;
    }

    public void setDateReported(LocalDate dateReported) {
        this.dateReported = dateReported;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getImagePath() {
        return imagePath;
    }

    public void setImagePath(String imagePath) {
        this.imagePath = imagePath;
    }

    public String getContact() {
        return contact;
    }

    public void setContact(String contact) {
        this.contact = contact;
    }

    public String getPostedBy() {
        return postedBy;
    }

    public void setPostedBy(String postedBy) {
        this.postedBy = (postedBy != null) ? postedBy.trim() : null;
    }
}
