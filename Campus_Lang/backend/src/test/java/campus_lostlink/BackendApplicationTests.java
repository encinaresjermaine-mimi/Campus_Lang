package campus_lostlink;

import campus_lostlink.dto.ItemRequest;
import campus_lostlink.model.FoundItem;
import campus_lostlink.model.Item;
import campus_lostlink.model.LostItem;
import campus_lostlink.service.ItemService;
import campus_lostlink.service.PhotoStorageService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class BackendApplicationTests {

    @Autowired
    private ItemService itemService;

    @Autowired
    private PhotoStorageService photoStorageService;

    @Test
    void contextLoads() {
        assertNotNull(itemService);
        assertNotNull(photoStorageService);
    }

    @Test
    void testPostedByAuthorFieldValidationPersistenceAndEditing() throws IOException {
        // 1. Reject empty Posted By author name
        LostItem emptyAuthorItem = new LostItem(
                "Black Wallet",
                "Personal items",
                "Lost near library entrance.",
                "University Library",
                LocalDate.now(),
                "OPEN",
                "",
                "Ask at library desk.",
                "   "
        );
        assertThrows(IllegalArgumentException.class, () -> itemService.addItem(emptyAuthorItem));

        // 2. Test photo upload
        byte[] validJpegBytes = new byte[]{
                (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0,
                0x00, 0x10, 'J', 'F', 'I', 'F', 0x00, 0x01
        };
        MockMultipartFile mockPhoto = new MockMultipartFile(
                "file",
                "test-photo.jpg",
                "image/jpeg",
                validJpegBytes
        );
        String storedPath = photoStorageService.store(mockPhoto);
        assertNotNull(storedPath);

        // 3. Save LostItem with Posted By field (trimmed)
        LostItem lostItem = new LostItem(
                "Black Wallet",
                "Personal items",
                "Black wallet lost near the library entrance.",
                "University Library",
                LocalDate.now(),
                "OPEN",
                storedPath,
                "Ask at the library desk.",
                "  John Michael Santos  "
        );

        Item savedLost = itemService.addItem(lostItem);
        assertNotNull(savedLost.getItemId());
        assertEquals("John Michael Santos", savedLost.getPostedBy());
        assertTrue(savedLost.displayDetails().contains("Posted by: John Michael Santos"));

        // 4. Save FoundItem with Posted By field
        FoundItem foundItem = new FoundItem(
                "Silver Keychain",
                "Personal items",
                "Found near student lounge.",
                "Student Lounge",
                LocalDate.now(),
                "OPEN",
                "",
                "Claim at security desk.",
                "Clarisse Mendoza"
        );
        Item savedFound = itemService.addItem(foundItem);
        assertNotNull(savedFound.getItemId());
        assertEquals("Clarisse Mendoza", savedFound.getPostedBy());

        // 5. Retrieve from MySQL and confirm Posted By persists
        Item fetchedFromDb = itemService.getItemById(savedLost.getItemId());
        assertEquals("John Michael Santos", fetchedFromDb.getPostedBy());
        assertEquals("Black Wallet", fetchedFromDb.getItemName());

        // 6. Edit report and update the Posted By author name without erasing existing information
        ItemRequest editRequest = new ItemRequest();
        editRequest.setItemName("Black Leather Wallet");
        editRequest.setCategory("Personal items");
        editRequest.setDescription("Black wallet lost near the library entrance.");
        editRequest.setLocation("University Library");
        editRequest.setDateReported(LocalDate.now());
        editRequest.setContact("Ask at the library desk.");
        editRequest.setStatus("CLAIMED");
        editRequest.setImagePath(storedPath);
        editRequest.setPostedBy("John M. Santos Jr.");

        Item editedItem = itemService.updateItem(savedLost.getItemId(), editRequest);
        assertEquals("John M. Santos Jr.", editedItem.getPostedBy());
        assertEquals("Black Leather Wallet", editedItem.getItemName());
        assertEquals("CLAIMED", editedItem.getStatus());
        assertEquals(storedPath, editedItem.getImagePath());

        // 7. Clean up test records
        itemService.deleteItem(savedLost.getItemId());
        itemService.deleteItem(savedFound.getItemId());
        List<Item> remaining = itemService.viewItems();
        assertTrue(remaining.stream().noneMatch(i -> i.getItemId().equals(savedLost.getItemId())));
    }
}
