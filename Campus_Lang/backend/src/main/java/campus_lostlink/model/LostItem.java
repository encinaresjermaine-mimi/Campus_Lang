package campus_lostlink.model;

import campus_lostlink.enums.ReportType;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import java.time.LocalDate;

/**
 * Concrete entity representing a lost-item report.
 *
 * OOP Principles:
 * - Inheritance: extends abstract class Item
 * - Polymorphism: overrides displayDetails() and getType()
 */
@Entity
@DiscriminatorValue("LOST")
public class LostItem extends Item {

    protected LostItem() {
        super();
    }

    public LostItem(String itemName, String category, String description,
                    String location, LocalDate dateReported,
                    String status, String imagePath) {

        super(itemName, category, description, location,
              dateReported, status, imagePath);
    }

    public LostItem(String itemName, String category, String description,
                    String location, LocalDate dateReported,
                    String status, String imagePath, String contact) {

        super(itemName, category, description, location,
              dateReported, status, imagePath, contact);
    }

    public LostItem(String itemName, String category, String description,
                    String location, LocalDate dateReported,
                    String status, String imagePath, String contact, String reporterName) {

        super(itemName, category, description, location,
              dateReported, status, imagePath, contact, reporterName);
    }

    @Override
    public String displayDetails() {
        return "Item Type: Lost Item\n" + super.displayDetails();
    }

    @Override
    public String getType() {
        return ReportType.LOST.getDisplayName();
    }
}
