package campus_lostlink.service;

import campus_lostlink.dto.ItemRequest;
import campus_lostlink.model.Item;

import java.util.List;

/**
 * Service interface defining operations for managing campus lost-and-found reports.
 *
 * OOP Principle: Abstraction — controllers depend on this interface rather than
 * concrete implementation details.
 */
public interface ItemService {

    Item addItem(Item item);

    List<Item> viewItems();

    Item getItemById(Long itemId);

    List<Item> searchItems(String keyword);

    List<Item> searchItems(String type, String category, String status, String keyword);

    Item updateStatus(Long itemId, String newStatus, String requesterToken);

    Item updateItem(Long itemId, ItemRequest request, String requesterToken);

    void deleteItem(Long itemId, String requesterToken);
}
