package campus_lostlink.service;

import campus_lostlink.dto.ItemRequest;
import campus_lostlink.enums.ReportStatus;
import campus_lostlink.exception.ForbiddenOperationException;
import campus_lostlink.exception.ResourceNotFoundException;
import campus_lostlink.model.Item;
import campus_lostlink.repository.ItemRepository;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Primary service implementation for managing lost-and-found item reports.
 *
 * Implements per-report private ownership key generation, SHA-256 hashing,
 * and backend ownership verification on all update, status change, and delete operations.
 */
@Service
public class LostAndFoundManager implements ItemService {

    private final ItemRepository itemRepository;
    private final PhotoStorageService photoStorageService;
    private final OwnerTokenService ownerTokenService;

    public LostAndFoundManager(
            ItemRepository itemRepository,
            PhotoStorageService photoStorageService,
            OwnerTokenService ownerTokenService) {

        this.itemRepository = itemRepository;
        this.photoStorageService = photoStorageService;
        this.ownerTokenService = ownerTokenService;
    }

    @Override
    public Item addItem(Item item) {
        if (item.getPostedBy() == null || item.getPostedBy().trim().isEmpty()) {
            throw new IllegalArgumentException("Your name is required.");
        }
        item.setPostedBy(item.getPostedBy().trim());

        if (item.getStatus() == null || item.getStatus().isBlank()) {
            item.setStatus(ReportStatus.OPEN.name());
        } else {
            ReportStatus initialStatus = ReportStatus.fromString(item.getStatus());
            validateStatusForReportType(item, initialStatus);
            item.setStatus(initialStatus.name());
        }

        // Generate a unique, cryptographically secure private owner key for this report.
        // Store ONLY its SHA-256 hash in MySQL, and return the raw key once to the creator.
        String rawOwnerKey = ownerTokenService.generateOwnerKey();
        String hashedOwnerKey = ownerTokenService.hashOwnerKey(rawOwnerKey);
        item.setOwnerTokenHash(hashedOwnerKey);

        Item saved = itemRepository.save(item);
        saved.setOwnerToken(rawOwnerKey);
        return saved;
    }

    @Override
    public List<Item> viewItems() {
        List<Item> items = itemRepository.findAllByOrderByDateReportedDescItemIdDesc();
        items.forEach(i -> i.setOwnerToken(null));
        return items;
    }

    @Override
    public Item getItemById(Long itemId) {
        Item item = itemRepository.findById(itemId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Report not found with ID: " + itemId));
        item.setOwnerToken(null);
        return item;
    }

    @Override
    public List<Item> searchItems(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return viewItems();
        }
        List<Item> items = itemRepository.searchByKeyword(keyword.trim());
        items.forEach(i -> i.setOwnerToken(null));
        return items;
    }

    @Override
    public List<Item> searchItems(String type, String category, String status, String keyword) {
        List<Item> baseList = (keyword != null && !keyword.isBlank())
                ? itemRepository.searchByKeyword(keyword.trim())
                : viewItems();

        return baseList.stream()
                .peek(i -> i.setOwnerToken(null))
                .filter(item -> {
                    if (type == null || type.isBlank() || type.equalsIgnoreCase("All")) {
                        return true;
                    }
                    if (type.equalsIgnoreCase("Resolved") || type.equalsIgnoreCase("Returned")) {
                        return "CLAIMED".equalsIgnoreCase(item.getStatus())
                                || "RESOLVED".equalsIgnoreCase(item.getStatus());
                    }
                    return item.getType().equalsIgnoreCase(type.trim());
                })
                .filter(item -> {
                    if (category == null || category.isBlank() || category.equalsIgnoreCase("All")) {
                        return true;
                    }
                    return item.getCategory() != null
                            && item.getCategory().equalsIgnoreCase(category.trim());
                })
                .filter(item -> {
                    if (status == null || status.isBlank() || status.equalsIgnoreCase("All")) {
                        return true;
                    }
                    String normalizedStatus = ReportStatus.fromString(status).name();
                    return normalizedStatus.equalsIgnoreCase(item.getStatus());
                })
                .collect(Collectors.toList());
    }

    @Override
    public Item updateStatus(Long itemId, String newStatus, String suppliedOwnerKey) {
        ReportStatus validatedStatus = ReportStatus.fromString(newStatus);

        Item item = getItemById(itemId);
        verifyReportOwnership(item, suppliedOwnerKey, "change the status of");
        validateStatusTransition(item, validatedStatus);

        item.updateStatus(validatedStatus.name());
        Item saved = itemRepository.save(item);
        saved.setOwnerToken(null);
        return saved;
    }

    @Override
    public Item updateItem(Long itemId, ItemRequest request, String suppliedOwnerKey) {
        Item existing = getItemById(itemId);
        verifyReportOwnership(existing, suppliedOwnerKey, "edit");

        if (request.getPostedBy() == null || request.getPostedBy().trim().isEmpty()) {
            throw new IllegalArgumentException("Your name is required.");
        }

        existing.setItemName(request.getItemName().trim());
        existing.setCategory(request.getCategory().trim());
        existing.setDescription(request.getDescription().trim());
        existing.setLocation(request.getLocation().trim());
        existing.setDateReported(request.getDateReported());
        existing.setContact(request.getContact().trim());
        existing.setPostedBy(request.getPostedBy().trim());

        if (request.getStatus() != null && !request.getStatus().isBlank()) {
            ReportStatus requestedStatus = ReportStatus.fromString(request.getStatus());
            ReportStatus currentStatus = ReportStatus.fromString(existing.getStatus());
            validateStatusForReportType(existing, requestedStatus);
            if (requestedStatus != currentStatus) {
                validateStatusTransition(existing, requestedStatus);
            }
            existing.updateStatus(requestedStatus.name());
        }

        String incomingImagePath = request.getImagePath();
        if (incomingImagePath != null) {
            String trimmedPath = incomingImagePath.trim();
            if (trimmedPath.isEmpty()) {
                if (existing.getImagePath() != null && !existing.getImagePath().isBlank()) {
                    photoStorageService.deletePhotoIfPresent(existing.getImagePath());
                    existing.setImagePath("");
                }
            } else if (!trimmedPath.equals(existing.getImagePath())) {
                photoStorageService.deletePhotoIfPresent(existing.getImagePath());
                existing.setImagePath(trimmedPath);
            }
        }

        Item saved = itemRepository.save(existing);
        saved.setOwnerToken(null);
        return saved;
    }

    @Override
    public void deleteItem(Long itemId, String suppliedOwnerKey) {
        Item item = getItemById(itemId);
        verifyReportOwnership(item, suppliedOwnerKey, "delete");

        photoStorageService.deletePhotoIfPresent(item.getImagePath());
        itemRepository.delete(item);
    }

    @Override
    public boolean verifyOwnership(Long itemId, String suppliedOwnerKey) {
        Item item = getItemById(itemId);
        verifyReportOwnership(item, suppliedOwnerKey, "manage");
        return true;
    }

    /**
     * Hashes the supplied owner key and compares it securely against the report's
     * stored SHA-256 hash. Rejects missing or non-matching keys with HTTP 403 Forbidden.
     */
    private void verifyReportOwnership(Item item, String suppliedOwnerKey, String actionVerb) {
        String storedHash = item.getOwnerTokenHash();
        if (storedHash == null || storedHash.isBlank()) {
            throw new ForbiddenOperationException(
                    "Forbidden: This report does not have an active owner key and cannot be modified.");
        }

        if (suppliedOwnerKey == null || suppliedOwnerKey.isBlank()) {
            throw new ForbiddenOperationException(
                    "Forbidden: Missing private report owner key. Only the original person who posted this report can " + actionVerb + " it.");
        }

        boolean verified = ownerTokenService.verifyOwnerKey(suppliedOwnerKey, storedHash);
        if (!verified) {
            throw new ForbiddenOperationException(
                    "Forbidden: Invalid report owner key. Only the original person who posted this report can " + actionVerb + " it.");
        }
    }

    /**
     * Ensures a LOST report never uses CLAIMED status and a FOUND report never uses RESOLVED (Returned) status.
     */
    private void validateStatusForReportType(Item item, ReportStatus targetStatus) {
        boolean isFound = "Found".equalsIgnoreCase(item.getType());
        if (!isFound && targetStatus == ReportStatus.CLAIMED) {
            throw new IllegalArgumentException(
                    "Invalid status for LOST report: A LOST report cannot be marked as Claimed. Use Returned (RESOLVED) instead.");
        }
        if (isFound && targetStatus == ReportStatus.RESOLVED) {
            throw new IllegalArgumentException(
                    "Invalid status for FOUND report: A FOUND report cannot be marked as Returned. Use Claimed (CLAIMED) instead.");
        }
    }

    /**
     * Validates allowed status transitions:
     * - LOST: Active (OPEN) -> Returned (RESOLVED), Returned (RESOLVED) -> Active (OPEN)
     * - FOUND: Active (OPEN) -> Claimed (CLAIMED), Claimed (CLAIMED) -> Active (OPEN)
     */
    private void validateStatusTransition(Item item, ReportStatus targetStatus) {
        validateStatusForReportType(item, targetStatus);

        ReportStatus currentStatus = ReportStatus.fromString(item.getStatus());
        boolean isFound = "Found".equalsIgnoreCase(item.getType());

        if (!isFound) {
            boolean allowedLostTransition =
                    (currentStatus == ReportStatus.OPEN && targetStatus == ReportStatus.RESOLVED)
                    || (currentStatus == ReportStatus.RESOLVED && targetStatus == ReportStatus.OPEN);
            if (!allowedLostTransition) {
                throw new IllegalArgumentException(
                        "Invalid status transition for LOST report from " + currentStatus.name() + " to " + targetStatus.name() + ".");
            }
        } else {
            boolean allowedFoundTransition =
                    (currentStatus == ReportStatus.OPEN && targetStatus == ReportStatus.CLAIMED)
                    || (currentStatus == ReportStatus.CLAIMED && targetStatus == ReportStatus.OPEN);
            if (!allowedFoundTransition) {
                throw new IllegalArgumentException(
                        "Invalid status transition for FOUND report from " + currentStatus.name() + " to " + targetStatus.name() + ".");
            }
        }
    }
}
