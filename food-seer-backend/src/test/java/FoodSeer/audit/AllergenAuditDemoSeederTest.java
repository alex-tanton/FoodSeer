package FoodSeer.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import FoodSeer.repositories.UserRepository;
import FoodSeer.service.impl.DataInitializer;

/** The demo profile seeds a staff account and a menu with every audit outcome. */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@ActiveProfiles("demo")
@Import({AllergenAuditDemoSeeder.class, AllergenAuditServiceImpl.class, DataInitializer.class,
    AllergenAuditDemoSeederTest.Encoder.class})
class AllergenAuditDemoSeederTest {

    @TestConfiguration
    static class Encoder {
        @Bean
        PasswordEncoder passwordEncoder() {
            return new BCryptPasswordEncoder();
        }
    }

    @Autowired
    private AllergenAuditDemoSeeder seeder;

    @Autowired
    private AllergenAuditService audit;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder encoder;

    private Map<String, AuditDtos.DishSummary> byName;

    @BeforeEach
    void setup() {
        seeder.seed();
        byName = new HashMap<>();
        for (final AuditDtos.DishSummary row : audit.menu()) {
            byName.put(row.foodName(), row);
        }
    }

    @Test
    void seedsAStaffAccount() {
        final var staff = users.findByUsername(AllergenAuditDemoSeeder.STAFF).orElseThrow();
        assertEquals("ROLE_STAFF", staff.getRole());
        assertTrue(encoder.matches(AllergenAuditDemoSeeder.PASSWORD, staff.getPassword()));
    }

    @Test
    void everyDemoDishIsOnTheInheritedMenuWithItsIngredients() {
        for (final String name : AllergenAuditDemoSeeder.INGREDIENTS.keySet()) {
            final AuditDtos.DishSummary row = byName.get(name);
            assertNotNull(row, name);
            assertTrue(row.hasIngredients(), name);
        }
    }

    @Test
    void fiveDishesNeedReviewWithTheExpectedMissingTags() {
        assertEquals(List.of("TREE-NUTS", "MILK", "SESAME"), byName.get("QUINOA SALAD").missingTags());
        assertEquals(List.of("MILK", "EGGS", "WHEAT"), byName.get("GARDEN SALAD").missingTags());
        assertEquals(List.of("GLUTEN"), byName.get("VEGETABLE SOUP").missingTags());
        assertEquals(List.of("PEANUTS", "WHEAT"), byName.get("TOFU BOWL").missingTags());
        assertEquals(List.of("MILK"), byName.get("PASTA").missingTags());
        for (final String name : List.of("QUINOA SALAD", "GARDEN SALAD", "VEGETABLE SOUP", "TOFU BOWL", "PASTA")) {
            assertEquals(AuditDtos.NEEDS_REVIEW, byName.get(name).status(), name);
        }
    }

    @Test
    void threeDishesAreCleanAndOneHasAnAdvisory() {
        for (final String name : List.of("HUMMUS WRAP", "CAESAR SALAD", "FRUIT SALAD")) {
            assertEquals(AuditDtos.CLEAN, byName.get(name).status(), name);
        }
        final AuditDtos.DishAudit fruit = audit.dish(byName.get("FRUIT SALAD").foodId());
        assertEquals(List.of("TREE-NUTS"), fruit.precautionary());
    }

    @Test
    void dishesTheDemoDoesNotTouchHaveNoIngredients() {
        assertFalse(byName.get("STEAK").hasIngredients());
        assertEquals(AuditDtos.NO_INGREDIENTS, byName.get("STEAK").status());
    }

    @Test
    void seedingTwiceDoesNothingTheSecondTime() {
        final long open = audit.summary().openFindings();
        assertFalse(seeder.seed());
        assertEquals(open, audit.summary().openFindings());
    }
}
