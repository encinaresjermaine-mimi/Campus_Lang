package campus_lostlink;

import campus_lostlink.dto.ItemRequest;
import campus_lostlink.exception.UnauthorizedActionException;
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
    void testCrudOwnershipProtectionAndAuthorAttribution() throws IOException {
        String authorToken = "test-owner-secret-token-123";
        String otherUserToken = "different-user-token-999";

        // 1. Test photo upload with valid JPEG magic bytes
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
        assertTrue(storedPath.startsWith("/uploads/"));
        assertTrue(storedPath.endsWith(".jpg"));

        // 2. Test creating a LostItem with author name and ownerToken
        LostItem lostItem = new LostItem(
                "JUnit Test Graphing Calculator",
                "School essentials",
                "Casio scientific calculator lost during math exam.",
                "Engineering Building · Room 204",
                LocalDate.now(),
                "OPEN",
                storedPath,
                "Return to Engineering Faculty Office.",
                "Jermaine Encinares"
        );
        lostItem.setOwnerToken(authorToken);

        Item saved = itemService.addItem(lostItem);
        assertNotNull(saved.getItemId());
        assertEquals("Lost", saved.getType());
        assertEquals("Jermaine Encinares", saved.getReporterName());
        assertTrue(saved.displayDetails().contains("Reported By: Jermaine Encinares"));

        // 3. Test search & filter
        List<Item> searchResults = itemService.searchItems("JUnit Test Graphing Calculator");
        assertFalse(searchResults.isEmpty());

        // 4. Verify another user CANNOT update status or delete this report
        assertThrows(UnauthorizedActionException.class, () ->
                itemService.updateStatus(saved.getItemId(), "CLAIMED", otherUserToken));
        assertThrows(UnauthorizedActionException.class, () ->
                itemService.deleteItem(saved.getItemId(), otherUserToken));

        // 5. Verify the original author CAN update status and edit
        Item updatedStatus = itemService.updateStatus(saved.getItemId(), "CLAIMED", authorToken);
        assertEquals("CLAIMED", updatedStatus.getStatus());

        ItemRequest updateReq = new ItemRequest();
        updateReq.setItemName("JUnit Test Graphing Calculator (Updated)");
        updateReq.setCategory("Electronics");
        updateReq.setDescription("Updated description for calculator.");
        updateReq.setLocation("Engineering Building · Room 205");
        updateReq.setDateReported(LocalDate.now());
        updateReq.setContact("Updated contact details.");
        updateReq.setReporterName("Jermaine Encinares");
        updateReq.setStatus("RESOLVED");
        updateReq.setImagePath(storedPath);

        Item edited = itemService.updateItem(saved.getItemId(), updateReq, authorToken);
        assertEquals("JUnit Test Graphing Calculator (Updated)", edited.getItemName());
        assertEquals("RESOLVED", edited.getStatus());

        // 6. Verify the original author CAN delete their report
        itemService.deleteItem(saved.getItemId(), authorToken);
        List<Item> afterDelete = itemService.viewItems();
        assertTrue(afterDelete.stream().noneMatch(i -> i.getItemId().equals(saved.getItemId())));
    }
}
