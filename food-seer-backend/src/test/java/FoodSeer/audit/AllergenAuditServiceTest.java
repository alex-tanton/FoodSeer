package FoodSeer.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import FoodSeer.entity.Food;
import FoodSeer.exception.ResourceNotFoundException;
import FoodSeer.repositories.FoodRepository;
import FoodSeer.service.AllergenMatcher;

/**
 * The staff workflow on real tables (H2): saving ingredients, keeping findings
 * in step, applying fixes and dismissing findings. Each test rolls back.
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import(AllergenAuditServiceImpl.class)
class AllergenAuditServiceTest {

    @Autowired
    private AllergenAuditService service;

    @Autowired
    private FoodRepository foods;

    @Autowired
    private AuditFindingRepository findings;

    @Autowired
    private DishIngredientsRepository ingredients;

    private Food hummus;
    private Food salad;

    @BeforeEach
    void setup() {
        hummus = foods.save(new Food("AUDIT HUMMUS PLATE", 10, 9, new ArrayList<>(List.of("GLUTEN"))));
        hummus.setRating(4.5);
        hummus.setNumberOfRatings(8);
        hummus = foods.save(hummus);
        salad = foods.save(new Food("AUDIT GREEN SALAD", 10, 8, new ArrayList<>()));
    }

    private AuditFinding onlyFinding(final Long foodId, final FindingStatus status) {
        final List<AuditFinding> matching = new ArrayList<>();
        for (final AuditFinding finding : findings.findByFoodIdOrderByCreatedAtAscIdAsc(foodId)) {
            if (finding.getStatus() == status) {
                matching.add(finding);
            }
        }
        assertEquals(1, matching.size(), "findings with status " + status);
        return matching.get(0);
    }

    // Menu and dish views

    @Test
    void dishesWithoutIngredientsAreListedAsNoIngredients() {
        AuditDtos.DishSummary row = null;
        for (final AuditDtos.DishSummary candidate : service.menu()) {
            if (candidate.foodId().equals(salad.getId())) {
                row = candidate;
            }
        }
        assertNotNull(row);
        assertEquals("AUDIT GREEN SALAD", row.foodName());
        assertFalse(row.hasIngredients());
        assertEquals(AuditDtos.NO_INGREDIENTS, row.status());
        assertEquals(0, row.openFindings());
        assertTrue(row.missingTags().isEmpty());
    }

    @Test
    void dishViewWithoutIngredientsHasNothingToShow() {
        final AuditDtos.DishAudit view = service.dish(salad.getId());
        assertEquals(AuditDtos.NO_INGREDIENTS, view.status());
        assertNull(view.ingredients());
        assertTrue(view.hits().isEmpty());
        assertTrue(view.openFindings().isEmpty());
        assertTrue(view.history().isEmpty());
    }

    // Saving ingredients

    @Test
    void savingIngredientsOpensAFindingWithItsEvidence() {
        final AuditDtos.DishAudit view = service.saveIngredients(hummus.getId(),
                "Chickpeas, tahini, lemon, pita bread", "staff_sam");

        assertEquals(AuditDtos.NEEDS_REVIEW, view.status());
        assertEquals(1, view.openFindings().size());
        final AuditDtos.Finding finding = view.openFindings().get(0);
        assertEquals("SESAME", finding.tag());
        assertEquals(List.of("SESAME"), finding.substances());
        assertEquals(List.of("tahini"), finding.evidence());
        assertEquals(FindingStatus.OPEN, finding.status());
        assertNotNull(finding.createdAt());
        assertEquals(2, view.hits().size());
    }

    @Test
    void savingIngredientsRecordsWhoSavedThemAndTrimsThem() {
        final AuditDtos.DishAudit view = service.saveIngredients(hummus.getId(), "   tahini, pita  ", "staff_sam");
        assertEquals("tahini, pita", view.ingredients());
        assertEquals("staff_sam", view.ingredientsUpdatedBy());
        assertNotNull(view.ingredientsUpdatedAt());
        assertEquals("tahini, pita", ingredients.findByFoodId(hummus.getId()).orElseThrow().getIngredientsText());
    }

    @Test
    void aDishWhoseTagsCoverEverythingIsClean() {
        final AuditDtos.DishAudit view = service.saveIngredients(hummus.getId(), "Chickpeas, lemon, pita", "staff_sam");
        assertEquals(AuditDtos.CLEAN, view.status());
        assertTrue(view.openFindings().isEmpty());
        assertTrue(findings.findByFoodIdOrderByCreatedAtAscIdAsc(hummus.getId()).isEmpty());
    }

    @Test
    void blankIngredientsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> service.saveIngredients(hummus.getId(), "  ", "staff_sam"));
        assertThrows(IllegalArgumentException.class, () -> service.saveIngredients(hummus.getId(), null, "staff_sam"));
        assertTrue(ingredients.findByFoodId(hummus.getId()).isEmpty());
    }

    @Test
    void overlongIngredientsAreRejected() {
        final String tooLong = "a".repeat(AllergenAuditServiceImpl.MAX_INGREDIENTS_LENGTH + 1);
        assertThrows(IllegalArgumentException.class,
                () -> service.saveIngredients(hummus.getId(), tooLong, "staff_sam"));
    }

    @Test
    void unknownDishesAreNotFound() {
        assertThrows(ResourceNotFoundException.class, () -> service.dish(999999L));
        assertThrows(ResourceNotFoundException.class, () -> service.saveIngredients(999999L, "tahini", "staff_sam"));
        assertThrows(ResourceNotFoundException.class, () -> service.audit(999999L));
    }

    // Keeping findings in step

    @Test
    void savingAgainKeepsOneOpenFindingPerTagWithTheLatestEvidence() {
        service.saveIngredients(hummus.getId(), "tahini, pita", "staff_sam");
        service.saveIngredients(hummus.getId(), "tahini, sesame seeds, pita", "staff_sam");

        final AuditFinding finding = onlyFinding(hummus.getId(), FindingStatus.OPEN);
        assertEquals("tahini | sesame seeds", finding.getEvidence());
        assertEquals(1, findings.findByFoodIdOrderByCreatedAtAscIdAsc(hummus.getId()).size());
    }

    @Test
    void auditingAgainWithNoChangeCreatesNothingNew() {
        service.saveIngredients(hummus.getId(), "tahini, pita", "staff_sam");
        service.audit(hummus.getId());
        service.audit(hummus.getId());
        assertEquals(1, findings.findByFoodIdOrderByCreatedAtAscIdAsc(hummus.getId()).size());
    }

    @Test
    void findingsThatNoLongerApplyAreCleared() {
        service.saveIngredients(hummus.getId(), "tahini, pita", "staff_sam");
        final AuditDtos.DishAudit view = service.saveIngredients(hummus.getId(), "chickpeas, pita", "staff_sam");

        assertEquals(AuditDtos.CLEAN, view.status());
        final AuditFinding cleared = onlyFinding(hummus.getId(), FindingStatus.CLEARED);
        assertEquals(AllergenAuditServiceImpl.AUDITOR, cleared.getResolvedBy());
        assertNotNull(cleared.getResolvedAt());
        assertEquals(1, view.history().size());
    }

    @Test
    void removingATagOutsideTheAuditorOpensAFindingAgain() {
        service.saveIngredients(hummus.getId(), "tahini, pita", "staff_sam");
        service.applyFix(onlyFinding(hummus.getId(), FindingStatus.OPEN).getId(), "staff_sam");

        final Food edited = foods.findById(hummus.getId()).orElseThrow();
        edited.setAllergies(new ArrayList<>(List.of("GLUTEN")));
        foods.save(edited);
        final AuditDtos.DishAudit view = service.audit(hummus.getId());

        assertEquals(AuditDtos.NEEDS_REVIEW, view.status());
        assertEquals("SESAME", view.openFindings().get(0).tag());
    }

    @Test
    void auditingWithoutIngredientsIsAConflict() {
        assertThrows(IllegalStateException.class, () -> service.audit(salad.getId()));
    }

    // Applying a fix

    @Test
    void applyingAFixAddsTheTagAndKeepsTheOtherTags() {
        service.saveIngredients(hummus.getId(), "tahini, pita", "staff_sam");
        final AuditFinding open = onlyFinding(hummus.getId(), FindingStatus.OPEN);

        final AuditDtos.DishAudit view = service.applyFix(open.getId(), "staff_sam");

        assertEquals(AuditDtos.CLEAN, view.status());
        assertEquals(List.of("GLUTEN", "SESAME"), foods.findById(hummus.getId()).orElseThrow().getAllergies());
        final AuditFinding fixed = onlyFinding(hummus.getId(), FindingStatus.FIXED);
        assertEquals("staff_sam", fixed.getResolvedBy());
        assertNotNull(fixed.getResolvedAt());
        assertEquals("Added the SESAME tag.", fixed.getNote());
    }

    @Test
    void applyingAFixKeepsTheDishRating() {
        service.saveIngredients(hummus.getId(), "tahini, pita", "staff_sam");
        service.applyFix(onlyFinding(hummus.getId(), FindingStatus.OPEN).getId(), "staff_sam");

        final Food after = foods.findById(hummus.getId()).orElseThrow();
        assertEquals(4.5, after.getRating());
        assertEquals(8, after.getNumberOfRatings());
        assertEquals(10, after.getAmount());
        assertEquals(9, after.getPrice());
    }

    @Test
    void theFixedTagIsWhatEveryOtherFeatureReads() {
        service.saveIngredients(salad.getId(), "greens, toasted almonds", "staff_sam");
        final Food before = foods.findById(salad.getId()).orElseThrow();
        assertFalse(AllergenMatcher.foodDeclaresAllergen(before.getAllergies(), "ALMOND"));

        service.applyFix(onlyFinding(salad.getId(), FindingStatus.OPEN).getId(), "staff_sam");

        final Food after = foods.findById(salad.getId()).orElseThrow();
        assertTrue(AllergenMatcher.foodDeclaresAllergen(after.getAllergies(), "ALMOND"));
        assertTrue(AllergenMatcher.restrictionsAffectedBy("tree nuts", after.getAllergies().get(0)));
    }

    @Test
    void aFindingCanOnlyBeFixedOnce() {
        service.saveIngredients(hummus.getId(), "tahini, pita", "staff_sam");
        final Long id = onlyFinding(hummus.getId(), FindingStatus.OPEN).getId();
        service.applyFix(id, "staff_sam");
        assertThrows(IllegalStateException.class, () -> service.applyFix(id, "staff_sam"));
        assertThrows(IllegalStateException.class, () -> service.dismiss(id, "changed my mind", "staff_sam"));
    }

    @Test
    void unknownFindingsAreNotFound() {
        assertThrows(ResourceNotFoundException.class, () -> service.applyFix(999999L, "staff_sam"));
        assertThrows(ResourceNotFoundException.class, () -> service.dismiss(999999L, "reason", "staff_sam"));
    }

    // Dismissing

    @Test
    void dismissingRecordsTheReasonAndClearsTheReview() {
        service.saveIngredients(hummus.getId(), "tahini, pita", "staff_sam");
        final Long id = onlyFinding(hummus.getId(), FindingStatus.OPEN).getId();

        final AuditDtos.DishAudit view = service.dismiss(id, "  Tahini is served on the side  ", "staff_sam");

        assertEquals(AuditDtos.CLEAN, view.status());
        final AuditFinding dismissed = onlyFinding(hummus.getId(), FindingStatus.DISMISSED);
        assertEquals("Tahini is served on the side", dismissed.getNote());
        assertEquals("staff_sam", dismissed.getResolvedBy());
        assertEquals(List.of("GLUTEN"), foods.findById(hummus.getId()).orElseThrow().getAllergies());
    }

    @Test
    void dismissingNeedsAReason() {
        service.saveIngredients(hummus.getId(), "tahini, pita", "staff_sam");
        final Long id = onlyFinding(hummus.getId(), FindingStatus.OPEN).getId();
        assertThrows(IllegalArgumentException.class, () -> service.dismiss(id, " ", "staff_sam"));
        assertThrows(IllegalArgumentException.class, () -> service.dismiss(id, null, "staff_sam"));
        final String tooLong = "a".repeat(AllergenAuditServiceImpl.MAX_REASON_LENGTH + 1);
        assertThrows(IllegalArgumentException.class, () -> service.dismiss(id, tooLong, "staff_sam"));
        assertEquals(FindingStatus.OPEN, findings.findById(id).orElseThrow().getStatus());
    }

    @Test
    void aDismissedFindingStaysDismissedForTheSameEvidence() {
        service.saveIngredients(hummus.getId(), "tahini, pita", "staff_sam");
        service.dismiss(onlyFinding(hummus.getId(), FindingStatus.OPEN).getId(), "served on the side", "staff_sam");

        final AuditDtos.DishAudit view = service.audit(hummus.getId());

        assertEquals(AuditDtos.CLEAN, view.status());
        assertEquals(1, findings.findByFoodIdOrderByCreatedAtAscIdAsc(hummus.getId()).size());
    }

    @Test
    void aDismissedFindingComesBackWhenTheEvidenceChanges() {
        service.saveIngredients(hummus.getId(), "tahini, pita", "staff_sam");
        service.dismiss(onlyFinding(hummus.getId(), FindingStatus.OPEN).getId(), "served on the side", "staff_sam");

        final AuditDtos.DishAudit view = service.saveIngredients(hummus.getId(), "tahini, sesame seeds, pita",
                "staff_sam");

        assertEquals(AuditDtos.NEEDS_REVIEW, view.status());
        assertEquals(List.of("tahini", "sesame seeds"), view.openFindings().get(0).evidence());
    }

    // Whole menu and summary

    @Test
    void auditingTheMenuAuditsEveryDishWithIngredients() {
        service.saveIngredients(hummus.getId(), "tahini, pita", "staff_sam");
        service.saveIngredients(salad.getId(), "greens, lemon", "staff_sam");

        final DishIngredients changed = ingredients.findByFoodId(salad.getId()).orElseThrow();
        changed.setIngredientsText("greens, shrimp, egg");
        ingredients.save(changed);

        final AuditDtos.MenuAuditResult result = service.auditMenu();

        assertTrue(result.dishesAudited() >= 2);
        assertTrue(result.dishesNeedingReview() >= 2);
        assertTrue(result.openFindings() >= 3);
        assertTrue(result.newFindings() >= 2);
    }

    @Test
    void dishViewShowsAdvisoriesUnsupportedTagsAndHistory() {
        final Food granola = foods.save(new Food("AUDIT GRANOLA", 5, 4, new ArrayList<>(List.of("SOY"))));
        service.saveIngredients(granola.getId(), "oats, almonds. May contain peanuts.", "staff_sam");
        service.applyFix(onlyFinding(granola.getId(), FindingStatus.OPEN).getId(), "staff_sam");

        final AuditDtos.DishAudit view = service.dish(granola.getId());

        assertEquals(AuditDtos.CLEAN, view.status());
        assertEquals(List.of("PEANUTS"), view.precautionary());
        assertEquals(List.of("SOY"), view.unsupported());
        assertEquals(1, view.history().size());
        assertEquals(FindingStatus.FIXED, view.history().get(0).status());
        assertEquals(List.of("SOY", "TREE NUTS"), view.tags());
    }

    @Test
    void summaryCountsDishesAndFindings() {
        final AuditDtos.Summary before = service.summary();
        service.saveIngredients(hummus.getId(), "tahini, pita", "staff_sam");
        service.saveIngredients(salad.getId(), "greens, lemon", "staff_sam");

        final AuditDtos.Summary after = service.summary();

        assertEquals(before.withIngredients() + 2, after.withIngredients());
        assertEquals(before.clean() + 1, after.clean());
        assertEquals(before.needsReview() + 1, after.needsReview());
        assertEquals(before.openFindings() + 1, after.openFindings());

        service.applyFix(onlyFinding(hummus.getId(), FindingStatus.OPEN).getId(), "staff_sam");
        final AuditDtos.Summary fixed = service.summary();
        assertEquals(before.fixed() + 1, fixed.fixed());
        assertEquals(before.openFindings(), fixed.openFindings());
    }
}
