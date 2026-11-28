package campus_lostlink.service;

import campus_lostlink.dto.ItemRequest;
import campus_lostlink.enums.ReportStatus;
import campus_lostlink.exception.ResourceNotFoundException;
import campus_lostlink.exception.UnauthorizedActionException;
import campus_lostlink.model.Item;
import campus_lostlink.repository.ItemRepository;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Primary service implementation for managing lost-and-found item reports.
 *
 * OOP Principles Demonstrated:
 * - Abstraction: implements the ItemService interface
 * - Encapsulation: private dependencies and internal ownership verification logic
 * - Polymorphism: operates uniformly on Item references (LostItem and FoundItem)
 *   and demonstrates method overloading on searchItems(...)
 */
@Service
public class LostAndFoundManager implements ItemService {

    private final ItemRepository itemRepository;
    private final PhotoStorageService photoStorageService;

    public LostAndFoundManager(
            ItemRepository itemRepository,
            PhotoStorageService photoStorageService) {

        this.itemRepository = itemRepository;
        this.photoStorageService = photoStorageService;
    }

    @Override
    public Item addItem(Item item) {
        if (item.getStatus() == null || item.getStatus().isBlank()) {
            item.setStatus(ReportStatus.OPEN.name());
        }
        if (item.getReporterName() == null || item.getReporterName().isBlank()) {
            item.setReporterName("Campus Member");
        }
        return itemRepository.save(item);
    }

    @Override
    public List<Item> viewItems() {
        return itemRepository.findAllByOrderByDateReportedDescItemIdDesc();
    }

    @Override
    public Item getItemById(Long itemId) {
        return itemRepository.findById(itemId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Report not found with ID: " + itemId));
    }

    /**
     * Search items by keyword across name, description, category, and location.
     * (Method Overloading 1 of 2)
     */
    @Override
    public List<Item> searchItems(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return viewItems();
        }
        return itemRepository.searchByKeyword(keyword.trim());
    }

    /**
     * Search and filter items combining report type, category, status, and keyword.
     * (Method Overloading 2 of 2)
     */
    @Override
    public List<Item> searchItems(String type, String category, String status, String keyword) {
        List<Item> baseList = (keyword != null && !keyword.isBlank())
                ? itemRepository.searchByKeyword(keyword.trim())
                : viewItems();

        return baseList.stream()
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
    public Item updateStatus(Long itemId, String newStatus, String requesterToken) {
        ReportStatus validatedStatus = ReportStatus.fromString(newStatus);

        Item item = getItemById(itemId);
        verifyOwnership(item, requesterToken, "update the status of");

        item.updateStatus(validatedStatus.name());
        return itemRepository.save(item);
    }

    @Override
    public Item updateItem(Long itemId, ItemRequest request, String requesterToken) {
        Item existing = getItemById(itemId);
        verifyOwnership(existing, requesterToken, "edit");

        existing.setItemName(request.getItemName().trim());
        existing.setCategory(request.getCategory().trim());
        existing.setDescription(request.getDescription().trim());
        existing.setLocation(request.getLocation().trim());
        existing.setDateReported(request.getDateReported());
        existing.setContact(request.getContact().trim());

        if (request.getReporterName() != null && !request.getReporterName().isBlank()) {
            existing.setReporterName(request.getReporterName().trim());
        }

        if (request.getStatus() != null && !request.getStatus().isBlank()) {
            existing.updateStatus(request.getStatus());
        }

        // Handle photo replacement
        String incomingImagePath = request.getImagePath();
        if (incomingImagePath != null) {
            String trimmedPath = incomingImagePath.trim();
            if (!trimmedPath.isEmpty() && !trimmedPath.equals(existing.getImagePath())) {
                photoStorageService.deletePhotoIfPresent(existing.getImagePath());
                existing.setImagePath(trimmedPath);
            }
        }

        return itemRepository.save(existing);
    }

    @Override
    public void deleteItem(Long itemId, String requesterToken) {
        Item item = getItemById(itemId);
        verifyOwnership(item, requesterToken, "delete");

        // Delete the associated photo file first
        photoStorageService.deletePhotoIfPresent(item.getImagePath());

        // Delete the record from MySQL
        itemRepository.delete(item);
    }

    /**
     * Verifies that the requester's client token matches the report's stored ownerToken.
     * Prevents users from modifying or deleting reports posted by other users.
     */
    private void verifyOwnership(Item item, String requesterToken, String actionVerb) {
        String storedOwnerToken = item.getOwnerToken();

        if (storedOwnerToken == null || storedOwnerToken.isBlank()) {
            throw new UnauthorizedActionException(
                    "You cannot " + actionVerb + " this campus report because it was posted by another user.");
        }

        if (requesterToken == null || requesterToken.isBlank() || !storedOwnerToken.equals(requesterToken.trim())) {
            throw new UnauthorizedActionException(
                    "You can only " + actionVerb + " reports that you posted yourself.");
        }
    }
}
