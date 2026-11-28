package FoodSeer.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import FoodSeer.dto.SurplusOfferRequest;
import FoodSeer.dto.SurplusReservationRequest;
import FoodSeer.entity.Food;
import FoodSeer.entity.SurplusOffer;
import FoodSeer.entity.User;
import FoodSeer.exception.ResourceNotFoundException;
import FoodSeer.repositories.FoodRepository;
import FoodSeer.repositories.SurplusOfferRepository;
import FoodSeer.repositories.UserRepository;
import FoodSeer.service.AllergenMatcher;
import FoodSeer.service.SurplusService;

/**
 * The staff workflow on real tables (H2): saving ingredients, keeping findings
 * in step, applying fixes and dismissing findings. Each test rolls back.
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import({ AllergenAuditServiceImpl.class, SurplusService.class })
class AllergenAuditServiceTest {

    @Autowired
    private AllergenAuditService service;

    @Autowired
    private FoodRepository foods;

    @Autowired
    private AuditFindingRepository findings;

    @Autowired
    private DishIngredientsRepository ingredients;

    @Autowired
    private SurplusService surplus;

    @Autowired
    private SurplusOfferRepository surplusOffers;

    @Autowired
    private UserRepository users;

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

    // Companion tags

    @Test
    void fixingMilkAlsoAddsDairy() {
        service.saveIngredients(salad.getId(), "greens, parmesan", "staff_sam");
        final AuditFinding open = onlyFinding(salad.getId(), FindingStatus.OPEN);
        assertEquals("MILK", open.getTag());

        final AuditDtos.DishAudit view = service.applyFix(open.getId(), "staff_sam");

        assertEquals(AuditDtos.CLEAN, view.status());
        assertEquals(List.of("MILK", "DAIRY"), foods.findById(salad.getId()).orElseThrow().getAllergies());
        assertEquals("Added MILK, DAIRY.", onlyFinding(salad.getId(), FindingStatus.FIXED).getNote());
    }

    @Test
    void fixingWheatAlsoAddsGluten() {
        service.saveIngredients(salad.getId(), "greens, wheat flour", "staff_sam");
        final AuditFinding open = onlyFinding(salad.getId(), FindingStatus.OPEN);
        assertEquals("WHEAT", open.getTag());

        service.applyFix(open.getId(), "staff_sam");

        assertEquals(List.of("WHEAT", "GLUTEN"), foods.findById(salad.getId()).orElseThrow().getAllergies());
    }

    @Test
    void aDishTaggedGlutenAlreadyCoversWheat() {
        // hummus already declares GLUTEN, which customers avoiding wheat also match
        final AuditDtos.DishAudit view = service.saveIngredients(hummus.getId(), "chickpeas, wheat flour",
                "staff_sam");

        assertEquals(AuditDtos.CLEAN, view.status());
        assertTrue(findings.findByFoodIdOrderByCreatedAtAscIdAsc(hummus.getId()).isEmpty());
        assertEquals(List.of("GLUTEN"), foods.findById(hummus.getId()).orElseThrow().getAllergies());
    }

    // Live surplus offers

    private Long publishHummusOffer(final Instant now) {
        return surplus.publish(new SurplusOfferRequest(hummus.getId(), "Chickpeas, tahini, pita",
                new BigDecimal("3.00"), 4, "Front desk", now.minusSeconds(60), now.plusSeconds(7200),
                now.plusSeconds(3600))).id();
    }

    private SurplusOffer savedOffer(final Long foodId, final Instant expiresAt, final int portions) {
        final SurplusOffer offer = new SurplusOffer();
        offer.setFoodId(foodId);
        offer.setFoodName("AUDIT OFFER");
        offer.setAllergens(new ArrayList<>(List.of("GLUTEN")));
        offer.setIngredients("Chickpeas, tahini");
        offer.setOriginalPrice(new BigDecimal("9.00"));
        offer.setDiscountedPrice(new BigDecimal("3.00"));
        offer.setRemainingPortions(portions);
        offer.setPickupLocation("Front desk");
        offer.setPickupStart(expiresAt.minusSeconds(3600));
        offer.setPickupEnd(expiresAt.plusSeconds(3600));
        offer.setExpiresAt(expiresAt);
        offer.setCreatedAt(expiresAt.minusSeconds(7200));
        return surplusOffers.save(offer);
    }

    @Test
    void aFixReachesLiveSurplusOffersSoReservationsAreBlocked() {
        final Instant now = Instant.now();
        users.save(User.builder().username("audit-sesame-customer").email("audit-sesame@test.example")
                .password("unused").dietaryRestrictions("sesame").build());
        final Long offerId = publishHummusOffer(now);
        assertEquals(List.of("GLUTEN"), surplusOffers.findById(offerId).orElseThrow().getAllergens());

        service.saveIngredients(hummus.getId(), "chickpeas, tahini", "staff_sam");
        service.applyFix(onlyFinding(hummus.getId(), FindingStatus.OPEN).getId(), "staff_sam");

        assertEquals(List.of("GLUTEN", "SESAME"), surplusOffers.findById(offerId).orElseThrow().getAllergens());
        assertEquals("Added SESAME. Updated 1 live surplus offer.",
                onlyFinding(hummus.getId(), FindingStatus.FIXED).getNote());
        assertThrows(IllegalArgumentException.class, () -> surplus.reserve(offerId, "audit-sesame-customer",
                new SurplusReservationRequest(1, now.plusSeconds(600))));
    }

    @Test
    void closedOffersAndOtherDishesKeepTheirTags() {
        final Instant now = Instant.now();
        final SurplusOffer expired = savedOffer(hummus.getId(), now.minusSeconds(600), 3);
        final SurplusOffer soldOut = savedOffer(hummus.getId(), now.plusSeconds(3600), 0);
        final SurplusOffer otherDish = savedOffer(salad.getId(), now.plusSeconds(3600), 3);

        service.saveIngredients(hummus.getId(), "chickpeas, tahini", "staff_sam");
        service.applyFix(onlyFinding(hummus.getId(), FindingStatus.OPEN).getId(), "staff_sam");

        assertEquals(List.of("GLUTEN"), surplusOffers.findById(expired.getId()).orElseThrow().getAllergens());
        assertEquals(List.of("GLUTEN"), surplusOffers.findById(soldOut.getId()).orElseThrow().getAllergens());
        assertEquals(List.of("GLUTEN"), surplusOffers.findById(otherDish.getId()).orElseThrow().getAllergens());
        assertEquals("Added SESAME.", onlyFinding(hummus.getId(), FindingStatus.FIXED).getNote());
    }

    // Long ingredient lists

    private static String longMilkList() {
        final StringBuilder text = new StringBuilder("rice");
        for (int lot = 1; lot <= 50; lot++) {
            text.append(", organic whole milk lot ").append(lot);
        }
        return text.toString();
    }

    @Test
    void aLongIngredientListSavesWithEvidenceThatFitsTheColumn() {
        final String text = longMilkList();
        assertTrue(text.length() > AllergenAuditServiceImpl.MAX_EVIDENCE_LENGTH);

        service.saveIngredients(salad.getId(), text, "staff_sam");
        findings.flush();

        final AuditFinding open = onlyFinding(salad.getId(), FindingStatus.OPEN);
        assertTrue(open.getEvidence().length() <= AllergenAuditServiceImpl.MAX_EVIDENCE_LENGTH);
        assertTrue(open.getEvidence().startsWith("organic whole milk lot 1 | "));
        assertTrue(open.getEvidence().endsWith(" more"));
    }

    @Test
    void aDismissedLongFindingStaysDismissedWhenTheSameListIsSavedAgain() {
        final String text = longMilkList();
        service.saveIngredients(salad.getId(), text, "staff_sam");
        service.dismiss(onlyFinding(salad.getId(), FindingStatus.OPEN).getId(), "Milk is listed on the menu board",
                "staff_sam");

        service.saveIngredients(salad.getId(), text, "staff_sam");

        onlyFinding(salad.getId(), FindingStatus.DISMISSED);
        assertTrue(findings.findByFoodIdOrderByCreatedAtAscIdAsc(salad.getId()).stream()
                .noneMatch(finding -> finding.getStatus() == FindingStatus.OPEN));
    }

    @Test
    void joinWithinKeepsShortListsWhole() {
        assertEquals("a | b", AllergenAuditServiceImpl.joinWithin(List.of("a", "b"), " | ", 1000));
        assertEquals("", AllergenAuditServiceImpl.joinWithin(List.of(), " | ", 1000));
    }

    @Test
    void joinWithinShortensASingleOverlongItem() {
        final String joined = AllergenAuditServiceImpl.joinWithin(List.of("x".repeat(1500), "y"), " | ", 1000);
        assertEquals(1000, joined.length());
        assertTrue(joined.endsWith("... | +1 more"));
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
        assertEquals("Added SESAME.", fixed.getNote());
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
        assertEquals(List.of("SOY", "TREE-NUTS"), view.tags());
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
