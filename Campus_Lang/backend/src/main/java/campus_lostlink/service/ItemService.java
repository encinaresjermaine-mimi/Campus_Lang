package campus_lostlink.service;

import campus_lostlink.dto.ItemRequest;
import campus_lostlink.model.Item;

import java.util.List;

/**
 * Service interface defining operations for managing campus lost-and-found reports.
 */
public interface ItemService {

    Item addItem(Item item);

    List<Item> viewItems();

    Item getItemById(Long itemId);

    List<Item> searchItems(String keyword);

    List<Item> searchItems(String type, String category, String status, String keyword);

    Item updateStatus(Long itemId, String newStatus, String suppliedOwnerKey);

    Item updateItem(Long itemId, ItemRequest request, String suppliedOwnerKey);

    void deleteItem(Long itemId, String suppliedOwnerKey);

    boolean verifyOwnership(Long itemId, String suppliedOwnerKey);
}
