package campus_lostlink.service;

import campus_lostlink.dto.ItemRequest;
import campus_lostlink.enums.ReportStatus;
import campus_lostlink.exception.ResourceNotFoundException;
import campus_lostlink.model.Item;
import campus_lostlink.repository.ItemRepository;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Primary service implementation for managing lost-and-found item reports.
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
        if (item.getPostedBy() == null || item.getPostedBy().trim().isEmpty()) {
            throw new IllegalArgumentException("Posted By (author name) is required.");
        }
        item.setPostedBy(item.getPostedBy().trim());

        if (item.getStatus() == null || item.getStatus().isBlank()) {
            item.setStatus(ReportStatus.OPEN.name());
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

    @Override
    public List<Item> searchItems(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return viewItems();
        }
        return itemRepository.searchByKeyword(keyword.trim());
    }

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
    public Item updateStatus(Long itemId, String newStatus) {
        ReportStatus validatedStatus = ReportStatus.fromString(newStatus);

        Item item = getItemById(itemId);
        item.updateStatus(validatedStatus.name());

        return itemRepository.save(item);
    }

    @Override
    public Item updateItem(Long itemId, ItemRequest request) {
        Item existing = getItemById(itemId);

        if (request.getPostedBy() == null || request.getPostedBy().trim().isEmpty()) {
            throw new IllegalArgumentException("Posted By (author name) is required.");
        }

        existing.setItemName(request.getItemName().trim());
        existing.setCategory(request.getCategory().trim());
        existing.setDescription(request.getDescription().trim());
        existing.setLocation(request.getLocation().trim());
        existing.setDateReported(request.getDateReported());
        existing.setContact(request.getContact().trim());
        existing.setPostedBy(request.getPostedBy().trim());

        if (request.getStatus() != null && !request.getStatus().isBlank()) {
            existing.updateStatus(request.getStatus());
        }

        // Preserve existing photo unless a new photo path is provided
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
    public void deleteItem(Long itemId) {
        Item item = getItemById(itemId);
        photoStorageService.deletePhotoIfPresent(item.getImagePath());
        itemRepository.delete(item);
    }
}
