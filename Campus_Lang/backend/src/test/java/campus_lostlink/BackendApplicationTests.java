package campus_lostlink;

import campus_lostlink.dto.ItemRequest;
import campus_lostlink.model.FoundItem;
import campus_lostlink.model.Item;
import campus_lostlink.model.LostItem;
import campus_lostlink.service.ItemService;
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
    private Validator validator;

    @Test
    void contextLoads() {
        assertNotNull(itemService);
        assertNotNull(photoStorageService);
        assertNotNull(validator);
    }

    @Test
    void testYourNameFieldManilaDateValidationSearchAndPersistence() throws IOException {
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

        // 6. Save LostItem and FoundItem with Your name (postedBy) in MySQL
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

        // 7. Verify searching by the reporter's name returns the matching report from MySQL
        List<Item> searchByAuthor = itemService.searchItems("John Michael Santos");
        assertTrue(searchByAuthor.stream().anyMatch(i -> i.getItemId().equals(savedLost.getItemId())),
                "Searching by reporter's name must return their report.");

        // 8. Clean up test records
        itemService.deleteItem(savedLost.getItemId());
        itemService.deleteItem(savedFound.getItemId());
    }
}
