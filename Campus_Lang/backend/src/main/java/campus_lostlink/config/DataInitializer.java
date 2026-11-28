package campus_lostlink.config;

import campus_lostlink.model.FoundItem;
import campus_lostlink.model.Item;
import campus_lostlink.model.LostItem;
import campus_lostlink.repository.ItemRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDate;
import java.util.List;

/**
 * Ensures existing database records have non-null contact details and author names,
 * and seeds initial realistic campus lost-and-found reports if the database has fewer than 2 records.
 * Never deletes or overwrites user-submitted records.
 */
@Configuration
public class DataInitializer {

    private static final String[] SAMPLE_AUTHORS = {
            "Jermaine Encinares",
            "Clarisse Mendoza",
            "Marcus Villanueva",
            "Sofia Reyes",
            "Daniel Bautista",
            "Hannah Cruz"
    };

    @Bean
    public CommandLineRunner initializeDatabase(ItemRepository itemRepository) {
        return args -> {
            List<Item> existingItems = itemRepository.findAll();

            int authorIdx = 0;
            for (Item item : existingItems) {
                boolean updated = false;
                if (item.getContact() == null || item.getContact().isBlank()) {
                    item.setContact("Ask at the CICS Department Office or Campus Lost & Found Desk.");
                    updated = true;
                }
                if (item.getStatus() == null || item.getStatus().isBlank()) {
                    item.setStatus("OPEN");
                    updated = true;
                }
                if (item.getReporterName() == null || item.getReporterName().isBlank()) {
                    item.setReporterName(SAMPLE_AUTHORS[authorIdx % SAMPLE_AUTHORS.length]);
                    updated = true;
                }
                if (item.getOwnerToken() == null || item.getOwnerToken().isBlank()) {
                    item.setOwnerToken("system-seed-protected");
                    updated = true;
                }
                authorIdx++;
                if (updated) {
                    itemRepository.save(item);
                }
            }

            // Seed initial campus items only when the database has 1 or fewer records
            if (existingItems.size() <= 1) {
                LocalDate today = LocalDate.now();

                if (existingItems.isEmpty()) {
                    FoundItem blueNotebook = new FoundItem(
                            "Test Blue Notebook",
                            "School essentials",
                            "A blue notebook found inside a classroom.",
                            "CICS Building",
                            today.minusDays(1),
                            "OPEN",
                            "/uploads/df662fc8-d7f4-4751-a102-3abbb8321166.jpg",
                            "Ask at the CICS Department Office or Campus Lost & Found Desk.",
                            "Jermaine Encinares"
                    );
                    blueNotebook.setOwnerToken("system-seed-protected");
                    itemRepository.save(blueNotebook);
                }

                FoundItem wallet = new FoundItem(
                        "Brown leather wallet",
                        "Personal items",
                        "A brown bi-fold leather wallet found near the main reading tables. Please describe the ID or cards inside to verify ownership.",
                        "Library · 2nd Floor Reading Area",
                        today,
                        "OPEN",
                        "",
                        "Turned over to the Main Library Information Desk (open 8:00 AM – 5:00 PM).",
                        "Clarisse Mendoza"
                );
                wallet.setOwnerToken("system-seed-protected");

                LostItem tumbler = new LostItem(
                        "Sage green insulated tumbler",
                        "Personal items",
                        "A 24oz matte sage green tumbler left after our morning programming lecture. Has a small botanical sticker near the base.",
                        "CICS Building · Room 302",
                        today.minusDays(1),
                        "OPEN",
                        "",
                        "Message via campus email or drop off at the CICS Student Council Room.",
                        "Marcus Villanueva"
                );
                tumbler.setOwnerToken("system-seed-protected");

                FoundItem headphones = new FoundItem(
                        "Black wireless over-ear headphones",
                        "Electronics",
                        "Black wireless headphones inside a hard travel pouch found on a study sofa. Owner must confirm the brand and serial/sticker detail.",
                        "Student Center Lounge",
                        today.minusDays(1),
                        "OPEN",
                        "",
                        "Available for verification at the Student Affairs Lost & Found Counter.",
                        "Sofia Reyes"
                );
                headphones.setOwnerToken("system-seed-protected");

                LostItem keys = new LostItem(
                        "Dorm keys with green woven strap",
                        "Personal items",
                        "A set of three silver keys attached to an olive-green woven wrist lanyard and a small brass bell.",
                        "Campus Canteen · Outdoor Tables",
                        today.minusDays(2),
                        "OPEN",
                        "",
                        "Please contact Campus Security Office at Gate 1 if found.",
                        "Daniel Bautista"
                );
                keys.setOwnerToken("system-seed-protected");

                LostItem toteBag = new LostItem(
                        "Cream canvas tote bag",
                        "Personal items",
                        "Canvas tote bag printed with 'good day.' containing a yellow highlighter pouch and an umbrella. Reunited with owner!",
                        "Main Academic Building · Lobby",
                        today.minusDays(3),
                        "RESOLVED",
                        "",
                        "Claimed and verified at the Main Building Guard Desk.",
                        "Hannah Cruz"
                );
                toteBag.setOwnerToken("system-seed-protected");

                itemRepository.saveAll(List.of(wallet, tumbler, headphones, keys, toteBag));
            }
        };
    }
}
