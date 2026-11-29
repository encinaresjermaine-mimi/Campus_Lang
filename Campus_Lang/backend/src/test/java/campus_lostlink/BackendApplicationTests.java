package campus_lostlink;

import campus_lostlink.controller.LostLinkController;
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
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class BackendApplicationTests {

    private static final ZoneId MANILA_ZONE = ZoneId.of("Asia/Manila");

    @Autowired
    private ItemService itemService;

    @Autowired
    private LostLinkController lostLinkController;

    @Autowired
    private PhotoStorageService photoStorageService;

    @Autowired
    private OwnerTokenService ownerTokenService;

    @Autowired
    private Validator validator;

    @Test
    void contextLoads() {
        assertNotNull(itemService);
        assertNotNull(lostLinkController);
        assertNotNull(photoStorageService);
        assertNotNull(ownerTokenService);
        assertNotNull(validator);
    }

    @Test
    void testScenariosAtoF_StatusTransitionsCategoriesCountersAndOwnership() throws IOException {
        LocalDate todayManila = LocalDate.now(MANILA_ZONE);
        LocalDate yesterdayManila = todayManila.minusDays(1);
        LocalDate tomorrowManila = todayManila.plusDays(1);

        // Date & "Your name" validation checks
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

        todayReq.setDateReported(yesterdayManila);
        assertTrue(validator.validate(todayReq).isEmpty(), "Past dates must be accepted.");

        todayReq.setDateReported(tomorrowManila);
        assertFalse(validator.validate(todayReq).isEmpty(), "Future dates after Asia/Manila today must be rejected.");

        todayReq.setDateReported(todayManila);
        todayReq.setPostedBy("   ");
        assertFalse(validator.validate(todayReq).isEmpty(), "Empty name must be rejected.");

        // Photo upload check
        byte[] validJpegBytes = new byte[]{
                (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0,
                0x00, 0x10, 'J', 'F', 'I', 'F', 0x00, 0x01
        };
        MockMultipartFile mockPhoto = new MockMultipartFile(
                "file", "test-photo.jpg", "image/jpeg", validJpegBytes
        );
        String storedPath = photoStorageService.store(mockPhoto);
        assertNotNull(storedPath);

        // Initial counter baseline (Scenario E)
        List<Item> initialAll = lostLinkController.getAllItems(null, null, null, null);
        int initialTotal = initialAll.size();
        long initialLost = initialAll.stream().filter(i -> "Lost".equalsIgnoreCase(i.getType())).count();
        long initialFound = initialAll.stream().filter(i -> "Found".equalsIgnoreCase(i.getType())).count();

        // ─── Scenario A & E: Submit LOST report ─────────────────────────────
        ItemRequest lostReq = new ItemRequest();
        lostReq.setType("Lost");
        lostReq.setItemName("Black Leather Wallet");
        lostReq.setCategory("Personal items");
        lostReq.setDescription("Black wallet lost near the library entrance.");
        lostReq.setLocation("CICS Building");
        lostReq.setDateReported(todayManila);
        lostReq.setStatus("OPEN");
        lostReq.setImagePath(storedPath);
        lostReq.setContact("Ask at the library desk.");
        lostReq.setPostedBy("  John Michael Santos  ");

        Item savedLost = lostLinkController.reportLostItem(lostReq);
        Long lostId = savedLost.getItemId();
        String userAOwnerKey = savedLost.getOwnerToken();
        assertNotNull(lostId);
        assertNotNull(userAOwnerKey);
        assertEquals("Lost", savedLost.getType());
        assertEquals("OPEN", savedLost.getStatus());
        assertEquals("John Michael Santos", savedLost.getPostedBy());

        // Check counters after adding LOST report (Total + 1, Lost + 1)
        List<Item> afterLost = lostLinkController.getAllItems(null, null, null, null);
        assertEquals(initialTotal + 1, afterLost.size());
        assertEquals(initialLost + 1, afterLost.stream().filter(i -> "Lost".equalsIgnoreCase(i.getType())).count());

        // ─── Scenario B & E: Submit FOUND report ────────────────────────────
        ItemRequest foundReq = new ItemRequest();
        foundReq.setType("Found");
        foundReq.setItemName("Red Insulated Tumbler");
        foundReq.setCategory("Personal items");
        foundReq.setDescription("Red tumbler found in CICS.");
        foundReq.setLocation("CICS Building");
        foundReq.setDateReported(todayManila);
        foundReq.setStatus("OPEN");
        foundReq.setImagePath("");
        foundReq.setContact("Give it to the guard.");
        foundReq.setPostedBy("Maria Clara Reyes");

        Item savedFound = lostLinkController.reportFoundItem(foundReq);
        Long foundId = savedFound.getItemId();
        String userBOwnerKey = savedFound.getOwnerToken();
        assertNotNull(foundId);
        assertNotNull(userBOwnerKey);
        assertNotEquals(userAOwnerKey, userBOwnerKey);
        assertEquals("Found", savedFound.getType());
        assertEquals("OPEN", savedFound.getStatus());

        // Check counters after adding FOUND report (Total + 2, Lost + 1, Found + 1)
        List<Item> afterFound = lostLinkController.getAllItems(null, null, null, null);
        assertEquals(initialTotal + 2, afterFound.size());
        assertEquals(initialLost + 1, afterFound.stream().filter(i -> "Lost".equalsIgnoreCase(i.getType())).count());
        assertEquals(initialFound + 1, afterFound.stream().filter(i -> "Found".equalsIgnoreCase(i.getType())).count());

        // ─── Scenario A: LOST report status transitions ─────────────────────
        // LOST report MUST NOT be allowed to transition to CLAIMED
        assertThrows(IllegalArgumentException.class,
                () -> lostLinkController.updateItemStatus(lostId, "CLAIMED", null, userAOwnerKey),
                "LOST report must reject transition to CLAIMED.");

        // Owner marks LOST report as Returned (RESOLVED)
        Item lostReturned = lostLinkController.updateItemStatus(lostId, "RESOLVED", null, userAOwnerKey);
        assertEquals("RESOLVED", lostReturned.getStatus());
        assertNull(lostReturned.getOwnerToken());

        // ─── Scenario B: FOUND report status transitions ────────────────────
        // FOUND report MUST NOT be allowed to transition to RESOLVED (Returned)
        assertThrows(IllegalArgumentException.class,
                () -> lostLinkController.updateItemStatus(foundId, "RESOLVED", null, userBOwnerKey),
                "FOUND report must reject transition to RESOLVED (Returned).");

        // Owner marks FOUND report as Claimed (CLAIMED)
        Item foundClaimed = lostLinkController.updateItemStatus(foundId, "CLAIMED", null, userBOwnerKey);
        assertEquals("CLAIMED", foundClaimed.getStatus());

        // ─── Scenario E: Counters must NOT decrease when reports are marked Returned or Claimed ─
        List<Item> afterCompletion = lostLinkController.getAllItems(null, null, null, null);
        assertEquals(initialTotal + 2, afterCompletion.size(), "Marking reports Returned/Claimed must not decrease Total Reports.");
        assertEquals(initialLost + 1, afterCompletion.stream().filter(i -> "Lost".equalsIgnoreCase(i.getType())).count());
        assertEquals(initialFound + 1, afterCompletion.stream().filter(i -> "Found".equalsIgnoreCase(i.getType())).count());

        // Verify Returned / Claimed section filtering on backend
        List<Item> completedSection = lostLinkController.getAllItems("Resolved", null, null, null);
        assertTrue(completedSection.stream().anyMatch(i -> i.getItemId().equals(lostId) && "RESOLVED".equals(i.getStatus())));
        assertTrue(completedSection.stream().anyMatch(i -> i.getItemId().equals(foundId) && "CLAIMED".equals(i.getStatus())));

        // ─── Scenario C: Reopen completed LOST and FOUND reports ────────────
        Item lostReopened = lostLinkController.updateItemStatus(lostId, "OPEN", null, userAOwnerKey);
        assertEquals("OPEN", lostReopened.getStatus());
        assertEquals("Lost", lostReopened.getType());

        Item foundReopened = lostLinkController.updateItemStatus(foundId, "OPEN", null, userBOwnerKey);
        assertEquals("OPEN", foundReopened.getStatus());
        assertEquals("Found", foundReopened.getType());

        // Verify no duplicate records were created when reopening
        List<Item> afterReopen = lostLinkController.getAllItems(null, null, null, null);
        assertEquals(initialTotal + 2, afterReopen.size(), "Reopening must not create duplicate records.");

        // ─── Scenario D: Ownership enforcement (HTTP 403 Forbidden) ─────────
        assertThrows(ForbiddenOperationException.class,
                () -> lostLinkController.updateItemStatus(lostId, "RESOLVED", null, null));
        assertThrows(ForbiddenOperationException.class,
                () -> lostLinkController.updateItemStatus(lostId, "RESOLVED", null, userBOwnerKey));
        assertThrows(ForbiddenOperationException.class,
                () -> lostLinkController.deleteItem(lostId, null));
        assertThrows(ForbiddenOperationException.class,
                () -> lostLinkController.deleteItem(lostId, userBOwnerKey));
        assertThrows(ForbiddenOperationException.class,
                () -> lostLinkController.verifyReportOwner(lostId, userBOwnerKey));

        Map<String, Object> verifiedOwner = lostLinkController.verifyReportOwner(lostId, userAOwnerKey);
        assertEquals(Boolean.TRUE, verifiedOwner.get("verified"));

        // ─── Scenario E: Deleting reports decreases counters appropriately ──
        lostLinkController.deleteItem(lostId, userAOwnerKey);
        List<Item> afterDeleteLost = lostLinkController.getAllItems(null, null, null, null);
        assertEquals(initialTotal + 1, afterDeleteLost.size());
        assertEquals(initialLost, afterDeleteLost.stream().filter(i -> "Lost".equalsIgnoreCase(i.getType())).count());
        assertEquals(initialFound + 1, afterDeleteLost.stream().filter(i -> "Found".equalsIgnoreCase(i.getType())).count());

        lostLinkController.deleteItem(foundId, userBOwnerKey);
        List<Item> afterDeleteFound = lostLinkController.getAllItems(null, null, null, null);
        assertEquals(initialTotal, afterDeleteFound.size());
        assertEquals(initialLost, afterDeleteFound.stream().filter(i -> "Lost".equalsIgnoreCase(i.getType())).count());
        assertEquals(initialFound, afterDeleteFound.stream().filter(i -> "Found".equalsIgnoreCase(i.getType())).count());
    }
}
