package FoodSeer.audit;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import FoodSeer.entity.Food;
import FoodSeer.entity.User;
import FoodSeer.repositories.FoodRepository;
import FoodSeer.repositories.UserRepository;
import FoodSeer.service.impl.DataInitializer;

/**
 * Seeds the allergen auditor demo: a staff account and ingredient lists for
 * dishes on the inherited menu, then audits the menu once. Five dishes come
 * out with missing tags and three come out clean, one with a "may contain"
 * advisory. Runs under the shared {@code demo} profile, and on its own under
 * {@code audit-demo} so the auditor demo does not depend on other features'
 * seed data.
 */
@Component
@Profile({"demo", "audit-demo"})
public class AllergenAuditDemoSeeder {

    static final String STAFF = "audit_staff";
    static final String PASSWORD = "audit123";

    /** Inherited dish name to the ingredient list the demo saves for it. */
    static final Map<String, String> INGREDIENTS = new LinkedHashMap<>();

    static {
        INGREDIENTS.put("QUINOA SALAD", "Quinoa, cucumber, cherry tomatoes, crumbled feta, toasted almonds, "
                + "lemon tahini dressing (tahini, lemon juice, olive oil)");
        INGREDIENTS.put("GARDEN SALAD", "Mixed greens, tomato, cucumber, croutons, "
                + "ranch dressing (buttermilk, egg yolk, garlic)");
        INGREDIENTS.put("VEGETABLE SOUP", "Vegetable broth, miso, carrots, celery, pearl barley, thyme");
        INGREDIENTS.put("TOFU BOWL", "Tofu, brown rice, edamame, sesame oil, "
                + "peanut sauce (peanuts, soy sauce, lime)");
        INGREDIENTS.put("PASTA", "Fresh egg pasta (durum wheat semolina, eggs), tomato sauce, basil, parmesan");
        INGREDIENTS.put("HUMMUS WRAP", "Flour tortilla, hummus (chickpeas, tahini, lemon), spinach, roasted peppers");
        INGREDIENTS.put("CAESAR SALAD", "Romaine, Caesar dressing, croutons, shaved parmesan");
        INGREDIENTS.put("FRUIT SALAD", "Apple, grapes, melon, honey lime dressing. "
                + "Prepared in a kitchen that also handles tree nuts.");
    }

    private final UserRepository users;
    private final FoodRepository foods;
    private final AllergenAuditService audit;
    private final DataInitializer dataInitializer;
    private final PasswordEncoder passwordEncoder;

    @Autowired
    public AllergenAuditDemoSeeder(final UserRepository users, final FoodRepository foods,
            final AllergenAuditService audit, final DataInitializer dataInitializer,
            final PasswordEncoder passwordEncoder) {
        this.users = users;
        this.foods = foods;
        this.audit = audit;
        this.dataInitializer = dataInitializer;
        this.passwordEncoder = passwordEncoder;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        seed();
    }

    /**
     * Seeds the demo once.
     *
     * @return true if anything was created
     */
    public boolean seed() {
        if (users.existsByUsername(STAFF)) {
            return false;
        }
        // All demo seeders run on ApplicationReadyEvent in no fixed order, so make
        // sure the inherited menu exists first. DataInitializer is idempotent.
        if (foods.count() == 0) {
            dataInitializer.onApplicationReady();
        }
        users.save(User.builder().username(STAFF).email(STAFF + "@demo.foodseer")
                .password(passwordEncoder.encode(PASSWORD)).role("ROLE_STAFF").build());

        for (final Map.Entry<String, String> dish : INGREDIENTS.entrySet()) {
            final Optional<Food> food = foods.findByFoodName(dish.getKey());
            if (food.isPresent()) {
                audit.saveIngredients(food.get().getId(), dish.getValue(), STAFF);
            }
        }
        return true;
    }
}
