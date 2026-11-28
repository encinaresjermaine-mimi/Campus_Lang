package campus_lostlink.model;

import campus_lostlink.enums.ReportStatus;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDate;

/**
 * Abstract base entity for all campus lost-and-found item reports.
 *
 * OOP Principles Demonstrated:
 * 1. Encapsulation: All fields are private and accessed/mutated via validated getters and setters.
 * 2. Inheritance: Common properties and behaviors live in Item, inherited by LostItem and FoundItem.
 * 3. Abstraction: Declared abstract so only concrete report types (LostItem, FoundItem) can be instantiated.
 * 4. Polymorphism: Abstract method getType() and overridable displayDetails() / updateStatus() behave
 *    differently depending on the concrete subclass.
 */
@Entity
@Table(name = "items")
@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
@DiscriminatorColumn(name = "item_type")
public abstract class Item {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long itemId;

    @Column(nullable = false)
    private String itemName;

    private String category;

    @Column(length = 1000)
    private String description;

    private String location;

    private LocalDate dateReported;

    private String status;

    private String imagePath;

    @Column(length = 500)
    private String contact;

    @Column(length = 120)
    private String reporterName;

    @JsonIgnore
    @Column(length = 128)
    private String ownerToken;

    @Transient
    private boolean ownedByMe;

    // Required by JPA
    protected Item() {
    }

    // Constructor with core fields
    public Item(String itemName, String category, String description,
                String location, LocalDate dateReported,
                String status, String imagePath) {

        this.itemName = itemName;
        this.category = category;
        this.description = description;
        this.location = location;
        this.dateReported = dateReported;
        this.status = (status == null || status.isBlank())
                ? ReportStatus.OPEN.name()
                : ReportStatus.fromString(status).name();
        this.imagePath = imagePath;
    }

    // Overloaded constructor including contact information
    public Item(String itemName, String category, String description,
                String location, LocalDate dateReported,
                String status, String imagePath, String contact) {
        this(itemName, category, description, location, dateReported, status, imagePath);
        this.contact = contact;
    }

    // Overloaded constructor including contact and reporter (author) name
    public Item(String itemName, String category, String description,
                String location, LocalDate dateReported,
                String status, String imagePath, String contact, String reporterName) {
        this(itemName, category, description, location, dateReported, status, imagePath, contact);
        this.reporterName = reporterName;
    }

    /**
     * Format item details for logging or display.
     * Subclasses override this method to prepend their report type details.
     */
    public String displayDetails() {
        return "Item Name: " + itemName
                + "\nReported By: " + (reporterName != null ? reporterName : "Campus Member")
                + "\nCategory: " + category
                + "\nDescription: " + description
                + "\nLocation: " + location
                + "\nDate Reported: " + dateReported
                + "\nStatus: " + status
                + "\nContact: " + contact;
    }

    /**
     * Update the report status after validating it via ReportStatus enum.
     */
    public void updateStatus(String newStatus) {
        ReportStatus validated = ReportStatus.fromString(newStatus);
        this.status = validated.name();
    }

    /**
     * Abstract method returning the human-readable report type ("Lost" or "Found").
     */
    public abstract String getType();

    // Getters and Setters (Encapsulation)

    public Long getItemId() {
        return itemId;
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
        this.status = (status == null || status.isBlank())
                ? ReportStatus.OPEN.name()
                : ReportStatus.fromString(status).name();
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

    public boolean isOwnedByMe() {
        return ownedByMe;
    }

    public void setOwnedByMe(boolean ownedByMe) {
        this.ownedByMe = ownedByMe;
    }
}
