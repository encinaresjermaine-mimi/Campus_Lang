package campus_lostlink;

import campus_lostlink.dto.ItemRequest;
import campus_lostlink.exception.ForbiddenOperationException;
import campus_lostlink.model.FoundItem;
import campus_lostlink.model.Item;
import campus_lostlink.model.LostItem;
import campus_lostlink.service.ItemService;
import campus_lostlink.service.OwnerTokenService;
import campus_lostlink.service.PhotoStorageService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class BackendApplicationTests {

    private static final ZoneId MANILA_ZONE = ZoneId.of("Asia/Manila");

    @Autowired
    private ItemService itemService;

    @Autowired
    private PhotoStorageService photoStorageService;

    @Autowired
    private OwnerTokenService ownerTokenService;

    @Autowired
    private Validator validator;

    @Test
    void contextLoads() {
        assertNotNull(itemService);
        assertNotNull(photoStorageService);
        assertNotNull(ownerTokenService);
        assertNotNull(validator);
    }

    @Test
    void testReportOwnershipYourNameFieldAndManilaDateValidation() throws IOException {
        LocalDate todayManila = LocalDate.now(MANILA_ZONE);
        LocalDate yesterdayManila = todayManila.minusDays(1);
        LocalDate tomorrowManila = todayManila.plusDays(1);

        // 1. Verify Today's Philippine date (Asia/Manila) is accepted by ItemRequest validation
        ItemRequest todayReq = new ItemRequest();
        todayReq.setItemName("Red Tumbler");
        todayReq.setCategory("Personal items");
        todayReq.setDescription("Red insulated tumbler.");
        todayReq.setLocation("CICS Building");
        todayReq.setDateReported(todayManila);
        todayReq.setContact("Give it to the guard.");
        todayReq.setPostedBy("John Michael Santos");

        Set<ConstraintViolation<ItemRequest>> todayViolations = validator.validate(todayReq);
        assertTrue(todayViolations.isEmpty(), "Today's date in Asia/Manila (" + todayManila + ") must be accepted.");

        // 2. Verify Past date is accepted
        todayReq.setDateReported(yesterdayManila);
        assertTrue(validator.validate(todayReq).isEmpty(), "Past dates must be accepted.");

        // 3. Verify Future date (after current Philippine date) is rejected
        todayReq.setDateReported(tomorrowManila);
        Set<ConstraintViolation<ItemRequest>> futureViolations = validator.validate(todayReq);
        assertFalse(futureViolations.isEmpty(), "Future dates after Asia/Manila today must be rejected.");

        // 4. Verify empty name is rejected
        todayReq.setDateReported(todayManila);
        todayReq.setPostedBy("   ");
        assertFalse(validator.validate(todayReq).isEmpty(), "Empty name must be rejected.");

        // 5. Test photo upload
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

        // 6. User A submits a LostItem report and receives a unique private ownerToken once
        LostItem lostItem = new LostItem(
                "Black Wallet",
                "Personal items",
                "Black wallet lost near the library entrance.",
                "CICS Building",
                todayManila,
                "OPEN",
                storedPath,
                "Ask at the library desk.",
                "  John Michael Santos  "
        );
        Item savedLost = itemService.addItem(lostItem);
        assertNotNull(savedLost.getItemId());
        assertEquals("John Michael Santos", savedLost.getPostedBy());

        String userAOwnerKey = savedLost.getOwnerToken();
        assertNotNull(userAOwnerKey, "Raw owner key must be returned once upon report creation.");
        assertTrue(userAOwnerKey.length() >= 40, "Owner key must have high cryptographic entropy.");
        assertNotNull(savedLost.getOwnerTokenHash(), "SHA-256 hash of owner key must be stored.");
        assertNotEquals(userAOwnerKey, savedLost.getOwnerTokenHash(), "Raw owner key must never be stored in plain text.");
        assertEquals(64, savedLost.getOwnerTokenHash().length(), "Stored hash must be a 64-char SHA-256 hex digest.");

        // 7. User B submits a FoundItem report and receives a different private ownerToken
        FoundItem foundItem = new FoundItem(
                "Red Tumbler",
                "Personal items",
                "Red tumbler found in CICS.",
                "CICS Building",
                todayManila,
                "OPEN",
                "",
                "Give it to the guard.",
                "Maria Clara Reyes"
        );
        Item savedFound = itemService.addItem(foundItem);
        assertNotNull(savedFound.getItemId());
        assertEquals("Maria Clara Reyes", savedFound.getPostedBy());

        String userBOwnerKey = savedFound.getOwnerToken();
        assertNotNull(userBOwnerKey);
        assertNotEquals(userAOwnerKey, userBOwnerKey, "Each report must receive a unique random private owner key.");

        // 8. Verify public retrieval never exposes ownerToken
        Item fetchedById = itemService.getItemById(savedLost.getItemId());
        assertNull(fetchedById.getOwnerToken(), "Public getItemById must not expose raw ownerToken.");

        List<Item> searchByAuthor = itemService.searchItems("John Michael Santos");
        assertTrue(searchByAuthor.stream().anyMatch(i -> i.getItemId().equals(savedLost.getItemId())),
                "Searching by reporter's name must return their report.");
        assertTrue(searchByAuthor.stream().allMatch(i -> i.getOwnerToken() == null),
                "Public search results must never expose raw ownerToken.");

        // 9. Verify unauthorized status changes, edits, and deletions are rejected with ForbiddenOperationException (HTTP 403)
        assertThrows(ForbiddenOperationException.class,
                () -> itemService.updateStatus(savedLost.getItemId(), "CLAIMED", null),
                "Missing owner key must be rejected with 403 Forbidden.");

        assertThrows(ForbiddenOperationException.class,
                () -> itemService.updateStatus(savedLost.getItemId(), "CLAIMED", userBOwnerKey),
                "User B's owner key must not be able to change User A's report status.");

        ItemRequest maliciousEdit = new ItemRequest();
        maliciousEdit.setItemName("Tampered Title");
        maliciousEdit.setCategory("Personal items");
        maliciousEdit.setDescription("Tampered description");
        maliciousEdit.setLocation("CICS Building");
        maliciousEdit.setDateReported(todayManila);
        maliciousEdit.setContact("Tampered contact");
        // Even if the attacker enters the exact same author name "John Michael Santos",
        // ownership is verified by the private key hash, never by the public name!
        maliciousEdit.setPostedBy("John Michael Santos");

        assertThrows(ForbiddenOperationException.class,
                () -> itemService.updateItem(savedLost.getItemId(), maliciousEdit, null),
                "Editing without an owner key must be rejected with 403 Forbidden.");

        assertThrows(ForbiddenOperationException.class,
                () -> itemService.updateItem(savedLost.getItemId(), maliciousEdit, userBOwnerKey),
                "Editing User A's report with User B's key must be rejected even if the same author name is supplied.");

        assertThrows(ForbiddenOperationException.class,
                () -> itemService.deleteItem(savedLost.getItemId(), null),
                "Deleting without an owner key must be rejected with 403 Forbidden.");

        assertThrows(ForbiddenOperationException.class,
                () -> itemService.deleteItem(savedLost.getItemId(), userBOwnerKey),
                "Deleting User A's report with User B's key must be rejected with 403 Forbidden.");

        // 10. Verify legitimate owner (User A) CAN verify, update status, edit, and delete their own report
        assertTrue(itemService.verifyOwnership(savedLost.getItemId(), userAOwnerKey));

        Item statusUpdated = itemService.updateStatus(savedLost.getItemId(), "CLAIMED", userAOwnerKey);
        assertEquals("CLAIMED", statusUpdated.getStatus());
        assertNull(statusUpdated.getOwnerToken());

        ItemRequest legitimateEdit = new ItemRequest();
        legitimateEdit.setItemName("Black Leather Wallet (Updated)");
        legitimateEdit.setCategory("Personal items");
        legitimateEdit.setDescription("Updated description by original owner.");
        legitimateEdit.setLocation("Main Library");
        legitimateEdit.setDateReported(todayManila);
        legitimateEdit.setContact("Ask at the main library counter.");
        legitimateEdit.setPostedBy("John Michael Santos");
        legitimateEdit.setImagePath(storedPath);

        Item editedItem = itemService.updateItem(savedLost.getItemId(), legitimateEdit, userAOwnerKey);
        assertEquals("Black Leather Wallet (Updated)", editedItem.getItemName());
        assertEquals("Main Library", editedItem.getLocation());

        // 11. Clean up test records using their respective owner keys
        itemService.deleteItem(savedLost.getItemId(), userAOwnerKey);
        itemService.deleteItem(savedFound.getItemId(), userBOwnerKey);
    }
}
