package FoodSeer.audit;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Stores the ingredient list for each dish.
 */
public interface DishIngredientsRepository extends JpaRepository<DishIngredients, Long> {

    /**
     * @param foodId
     *            the inherited Food id
     * @return the dish's ingredient list, if staff entered one
     */
    Optional<DishIngredients> findByFoodId(Long foodId);
}
