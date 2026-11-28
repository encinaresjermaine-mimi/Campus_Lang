package campus_lostlink.model;

import campus_lostlink.enums.ReportStatus;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.persistence.*;
import java.time.LocalDate;

/**
 * Abstract base entity for all campus lost-and-found item reports.
 *
 * Security & Ownership:
 * - ownerTokenHash stores only the SHA-256 hash of the report's private owner key
 *   and is annotated with @JsonIgnore so it is never exposed in any API response.
 * - ownerToken is a @Transient field populated ONLY once when a new report is created,
 *   and omitted (@JsonInclude(NON_NULL)) on all GET, PUT, and PATCH responses.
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

    @Column(name = "posted_by", length = 150)
    private String postedBy;

    @JsonIgnore
    @Column(name = "owner_token_hash", length = 128)
    private String ownerTokenHash;

    @Transient
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String ownerToken;

    protected Item() {
    }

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

    public Item(String itemName, String category, String description,
                String location, LocalDate dateReported,
                String status, String imagePath, String contact) {
        this(itemName, category, description, location, dateReported, status, imagePath);
        this.contact = contact;
    }

    public Item(String itemName, String category, String description,
                String location, LocalDate dateReported,
                String status, String imagePath, String contact, String postedBy) {
        this(itemName, category, description, location, dateReported, status, imagePath, contact);
        setPostedBy(postedBy);
    }

    public String displayDetails() {
        return "Item Name: " + itemName
                + "\nPosted by: " + postedBy
                + "\nCategory: " + category
                + "\nDescription: " + description
                + "\nLocation: " + location
                + "\nDate Reported: " + dateReported
                + "\nStatus: " + status
                + "\nContact: " + contact;
    }

    public void updateStatus(String newStatus) {
        ReportStatus validated = ReportStatus.fromString(newStatus);
        this.status = validated.name();
    }

    public abstract String getType();

    // Getters and Setters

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

    public String getPostedBy() {
        return postedBy;
    }

    public void setPostedBy(String postedBy) {
        this.postedBy = (postedBy != null) ? postedBy.trim() : null;
    }

    @JsonIgnore
    public String getOwnerTokenHash() {
        return ownerTokenHash;
    }

    public void setOwnerTokenHash(String ownerTokenHash) {
        this.ownerTokenHash = ownerTokenHash;
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public String getOwnerToken() {
        return ownerToken;
    }

    public void setOwnerToken(String ownerToken) {
        this.ownerToken = ownerToken;
    }
}
