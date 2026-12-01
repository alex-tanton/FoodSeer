package FoodSeer.audit;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * The ingredient list staff entered for one dish. Kept in its own table, keyed
 * by the inherited Food id, so the inherited foods table is not changed.
 */
@Entity
@Table(name = "dish_ingredients")
@Getter
@Setter
@NoArgsConstructor
public class DishIngredients {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Long foodId;

    @Column(nullable = false, length = 2000)
    private String ingredientsText;

    @Column(nullable = false)
    private Instant updatedAt;

    private String updatedBy;
}
