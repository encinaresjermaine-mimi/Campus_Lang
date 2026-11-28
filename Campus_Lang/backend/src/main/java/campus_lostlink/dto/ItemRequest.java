package campus_lostlink.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

/**
 * Request DTO for creating or updating a lost or found item report.
 */
public class ItemRequest {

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
    @PastOrPresent(message = "Report date cannot be in the future.")
    private LocalDate dateReported;

    @Size(max = 50, message = "Status must not exceed 50 characters.")
    private String status;

    @Size(max = 255, message = "Image path is too long.")
    private String imagePath;

    @NotBlank(message = "Contact instructions are required.")
    @Size(max = 500, message = "Contact instructions must not exceed 500 characters.")
    private String contact;

    @NotBlank(message = "Author / reporter name is required.")
    @Size(max = 120, message = "Author name must not exceed 120 characters.")
    private String reporterName;

    @Size(max = 128, message = "Owner token is too long.")
    private String ownerToken;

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

    public String getReporterName() {
        return reporterName;
    }

    public void setReporterName(String reporterName) {
        this.reporterName = reporterName;
    }

    public String getOwnerToken() {
        return ownerToken;
    }

    public void setOwnerToken(String ownerToken) {
        this.ownerToken = ownerToken;
    }
}
