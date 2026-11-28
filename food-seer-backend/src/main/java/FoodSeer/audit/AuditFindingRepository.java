package FoodSeer.audit;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Stores allergen audit findings and their history.
 */
public interface AuditFindingRepository extends JpaRepository<AuditFinding, Long> {

    /**
     * @param foodId
     *            the inherited Food id
     * @return every finding for the dish, oldest first
     */
    List<AuditFinding> findByFoodIdOrderByCreatedAtAscIdAsc(Long foodId);

    /**
     * @param status
     *            a finding status
     * @return how many findings have it
     */
    long countByStatus(FindingStatus status);
}
