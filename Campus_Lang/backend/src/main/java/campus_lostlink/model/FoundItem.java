package campus_lostlink.model;

import campus_lostlink.enums.ReportType;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import java.time.LocalDate;

/**
 * Concrete entity representing a found-item report.
 *
 * OOP Principles:
 * - Inheritance: extends abstract class Item
 * - Polymorphism: overrides displayDetails() and getType()
 */
@Entity
@DiscriminatorValue("FOUND")
public class FoundItem extends Item {

    protected FoundItem() {
        super();
    }

    public FoundItem(String itemName, String category, String description,
                     String location, LocalDate dateReported,
                     String status, String imagePath) {

        super(itemName, category, description, location,
              dateReported, status, imagePath);
    }

    public FoundItem(String itemName, String category, String description,
                     String location, LocalDate dateReported,
                     String status, String imagePath, String contact) {

        super(itemName, category, description, location,
              dateReported, status, imagePath, contact);
    }

    public FoundItem(String itemName, String category, String description,
                     String location, LocalDate dateReported,
                     String status, String imagePath, String contact, String reporterName) {

        super(itemName, category, description, location,
              dateReported, status, imagePath, contact, reporterName);
    }

    @Override
    public String displayDetails() {
        return "Item Type: Found Item\n" + super.displayDetails();
    }

    @Override
    public String getType() {
        return ReportType.FOUND.getDisplayName();
    }
}
