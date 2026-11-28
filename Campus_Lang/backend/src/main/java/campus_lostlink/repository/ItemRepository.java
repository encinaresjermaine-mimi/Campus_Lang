package campus_lostlink.repository;

import campus_lostlink.model.Item;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/**
 * Spring Data JPA Repository for Item entities.
 */
public interface ItemRepository extends JpaRepository<Item, Long> {

    List<Item> findByItemNameContainingIgnoreCase(String itemName);

    List<Item> findByCategoryIgnoreCase(String category);

    List<Item> findByStatusIgnoreCase(String status);

    @Query("SELECT i FROM Item i WHERE " +
           "LOWER(i.itemName) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
           "LOWER(i.description) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
           "LOWER(i.category) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
           "LOWER(i.location) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
           "LOWER(i.postedBy) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
           "ORDER BY i.dateReported DESC, i.itemId DESC")
    List<Item> searchByKeyword(@Param("keyword") String keyword);

    List<Item> findAllByOrderByDateReportedDescItemIdDesc();
}
