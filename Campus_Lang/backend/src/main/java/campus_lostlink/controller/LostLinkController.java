package campus_lostlink.controller;

import campus_lostlink.dto.ItemRequest;
import campus_lostlink.enums.ReportType;
import campus_lostlink.model.FoundItem;
import campus_lostlink.model.Item;
import campus_lostlink.model.LostItem;
import campus_lostlink.service.ItemService;
import campus_lostlink.service.PhotoStorageService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * REST Controller exposing both `/api/items` and `/api/reports` endpoints
 * with author attribution and ownership-protected modifications/deletions.
 */
@RestController
@RequestMapping("/api")
public class LostLinkController {

    private final ItemService itemService;
    private final PhotoStorageService photoStorageService;

    public LostLinkController(
            ItemService itemService,
            PhotoStorageService photoStorageService) {

        this.itemService = itemService;
        this.photoStorageService = photoStorageService;
    }

    // ─── Health Check ─────────────────────────────────────────────

    @GetMapping("/health")
    public Map<String, String> checkServer() {
        return Map.of("status", "Campus LostLink Backend is running!");
    }

    // ─── Retrieve & Filter Reports (/api/items and /api/reports) ──

    @GetMapping({"/items", "/reports"})
    public List<Item> getAllItems(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestHeader(value = "X-Owner-Token", required = false) String headerToken) {

        List<Item> items = (type != null || category != null || status != null || keyword != null)
                ? itemService.searchItems(type, category, status, keyword)
                : itemService.viewItems();

        markOwnership(items, headerToken);
        return items;
    }

    @GetMapping({"/items/{itemId}", "/reports/{itemId}"})
    public Item getItemById(
            @PathVariable Long itemId,
            @RequestHeader(value = "X-Owner-Token", required = false) String headerToken) {

        Item item = itemService.getItemById(itemId);
        markOwnership(List.of(item), headerToken);
        return item;
    }

    @GetMapping({"/items/search", "/reports/search"})
    public List<Item> searchItems(
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String keyword,
            @RequestHeader(value = "X-Owner-Token", required = false) String headerToken) {

        String query = (keyword != null && !keyword.isBlank()) ? keyword : name;
        List<Item> items = itemService.searchItems(query);
        markOwnership(items, headerToken);
        return items;
    }

    private void markOwnership(List<Item> items, String headerToken) {
        String token = (headerToken != null) ? headerToken.trim() : "";
        for (Item item : items) {
            boolean isOwner = !token.isEmpty()
                    && item.getOwnerToken() != null
                    && token.equals(item.getOwnerToken());
            item.setOwnedByMe(isOwner);
        }
    }

    // ─── Create Lost / Found Reports (JSON) ───────────────────────

    @PostMapping("/items/lost")
    @ResponseStatus(HttpStatus.CREATED)
    public Item reportLostItem(
            @Valid @RequestBody ItemRequest request,
            @RequestHeader(value = "X-Owner-Token", required = false) String headerToken) {

        LostItem item = new LostItem(
                request.getItemName().trim(),
                request.getCategory().trim(),
                request.getDescription().trim(),
                request.getLocation().trim(),
                request.getDateReported(),
                request.getStatus(),
                request.getImagePath(),
                request.getContact().trim(),
                request.getReporterName().trim()
        );
        item.setOwnerToken(resolveOwnerToken(headerToken, request.getOwnerToken()));
        return itemService.addItem(item);
    }

    @PostMapping("/items/found")
    @ResponseStatus(HttpStatus.CREATED)
    public Item reportFoundItem(
            @Valid @RequestBody ItemRequest request,
            @RequestHeader(value = "X-Owner-Token", required = false) String headerToken) {

        FoundItem item = new FoundItem(
                request.getItemName().trim(),
                request.getCategory().trim(),
                request.getDescription().trim(),
                request.getLocation().trim(),
                request.getDateReported(),
                request.getStatus(),
                request.getImagePath(),
                request.getContact().trim(),
                request.getReporterName().trim()
        );
        item.setOwnerToken(resolveOwnerToken(headerToken, request.getOwnerToken()));
        return itemService.addItem(item);
    }

    @PostMapping(value = "/reports", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public Item createReportJson(
            @Valid @RequestBody ItemRequest request,
            @RequestHeader(value = "X-Owner-Token", required = false) String headerToken) {

        ReportType reportType = ReportType.fromString(
                request.getType() != null ? request.getType() : "Lost");

        if (reportType == ReportType.FOUND) {
            return reportFoundItem(request, headerToken);
        }
        return reportLostItem(request, headerToken);
    }

    // ─── Create Report with Multipart FormData ────────────────────

    @PostMapping(value = {"/reports", "/items"}, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public Item createReportMultipart(
            @RequestParam("type") String type,
            @RequestParam("itemName") String itemName,
            @RequestParam("category") String category,
            @RequestParam("description") String description,
            @RequestParam("location") String location,
            @RequestParam("dateReported") LocalDate dateReported,
            @RequestParam("contact") String contact,
            @RequestParam(value = "reporterName", defaultValue = "Campus Member") String reporterName,
            @RequestParam(value = "status", defaultValue = "OPEN") String status,
            @RequestParam(value = "photo", required = false) MultipartFile photo,
            @RequestHeader(value = "X-Owner-Token", required = false) String headerToken) throws IOException {

        validateFields(itemName, category, description, location, dateReported, contact, reporterName);

        String imagePath = "";
        if (photo != null && !photo.isEmpty()) {
            imagePath = photoStorageService.store(photo);
        }

        ReportType reportType = ReportType.fromString(type);
        Item item;
        if (reportType == ReportType.FOUND) {
            item = new FoundItem(
                    itemName.trim(), category.trim(), description.trim(),
                    location.trim(), dateReported, status, imagePath,
                    contact.trim(), reporterName.trim());
        } else {
            item = new LostItem(
                    itemName.trim(), category.trim(), description.trim(),
                    location.trim(), dateReported, status, imagePath,
                    contact.trim(), reporterName.trim());
        }
        item.setOwnerToken(resolveOwnerToken(headerToken, null));

        return itemService.addItem(item);
    }

    // ─── Update Report (PUT JSON & Multipart — Owner Only) ────────

    @PutMapping(value = {"/items/{itemId}", "/reports/{itemId}"}, consumes = MediaType.APPLICATION_JSON_VALUE)
    public Item updateItem(
            @PathVariable Long itemId,
            @Valid @RequestBody ItemRequest request,
            @RequestHeader(value = "X-Owner-Token", required = false) String headerToken) {

        String token = resolveOwnerToken(headerToken, request.getOwnerToken());
        return itemService.updateItem(itemId, request, token);
    }

    @PutMapping(value = {"/items/{itemId}", "/reports/{itemId}"}, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Item updateItemMultipart(
            @PathVariable Long itemId,
            @RequestParam("itemName") String itemName,
            @RequestParam("category") String category,
            @RequestParam("description") String description,
            @RequestParam("location") String location,
            @RequestParam("dateReported") LocalDate dateReported,
            @RequestParam("contact") String contact,
            @RequestParam(value = "reporterName", defaultValue = "Campus Member") String reporterName,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "photo", required = false) MultipartFile photo,
            @RequestHeader(value = "X-Owner-Token", required = false) String headerToken) throws IOException {

        validateFields(itemName, category, description, location, dateReported, contact, reporterName);

        ItemRequest request = new ItemRequest();
        request.setItemName(itemName);
        request.setCategory(category);
        request.setDescription(description);
        request.setLocation(location);
        request.setDateReported(dateReported);
        request.setContact(contact);
        request.setReporterName(reporterName);
        request.setStatus(status);

        if (photo != null && !photo.isEmpty()) {
            request.setImagePath(photoStorageService.store(photo));
        }

        return itemService.updateItem(itemId, request, headerToken);
    }

    // ─── Update Report Status (PUT & PATCH — Owner Only) ──────────

    @RequestMapping(
            value = {"/items/{itemId}/status", "/reports/{itemId}/status"},
            method = {RequestMethod.PUT, RequestMethod.PATCH}
    )
    public Item updateItemStatus(
            @PathVariable Long itemId,
            @RequestParam(required = false) String status,
            @RequestBody(required = false) Map<String, String> body,
            @RequestHeader(value = "X-Owner-Token", required = false) String headerToken) {

        String resolvedStatus = status;
        if ((resolvedStatus == null || resolvedStatus.isBlank()) && body != null) {
            resolvedStatus = body.get("status");
        }
        if (resolvedStatus == null || resolvedStatus.isBlank()) {
            throw new IllegalArgumentException("Status value is required.");
        }

        return itemService.updateStatus(itemId, resolvedStatus, headerToken);
    }

    // ─── Delete Report (Owner Only) ───────────────────────────────

    @DeleteMapping({"/items/{itemId}", "/reports/{itemId}"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteItem(
            @PathVariable Long itemId,
            @RequestHeader(value = "X-Owner-Token", required = false) String headerToken) {

        itemService.deleteItem(itemId, headerToken);
    }

    // ─── Photo Upload Endpoint ────────────────────────────────────

    @PostMapping(
            value = "/photos",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> uploadPhoto(
            @RequestParam("file") MultipartFile file) throws IOException {

        String imagePath = photoStorageService.store(file);
        return Map.of("imagePath", imagePath);
    }

    private String resolveOwnerToken(String headerToken, String bodyToken) {
        if (headerToken != null && !headerToken.isBlank()) {
            return headerToken.trim();
        }
        if (bodyToken != null && !bodyToken.isBlank()) {
            return bodyToken.trim();
        }
        return "";
    }

    private void validateFields(
            String itemName,
            String category,
            String description,
            String location,
            LocalDate dateReported,
            String contact,
            String reporterName) {

        if (itemName == null || itemName.isBlank()) {
            throw new IllegalArgumentException("Item name is required.");
        }
        if (category == null || category.isBlank()) {
            throw new IllegalArgumentException("Category is required.");
        }
        if (description == null || description.isBlank()) {
            throw new IllegalArgumentException("Description is required.");
        }
        if (location == null || location.isBlank()) {
            throw new IllegalArgumentException("Location is required.");
        }
        if (dateReported == null) {
            throw new IllegalArgumentException("Report date is required.");
        }
        if (dateReported.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Report date cannot be in the future.");
        }
        if (contact == null || contact.isBlank()) {
            throw new IllegalArgumentException("Contact instructions are required.");
        }
        if (reporterName == null || reporterName.isBlank()) {
            throw new IllegalArgumentException("Author / reporter name is required.");
        }
    }
}
