package FoodSeer.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Plain unit tests for {@link AllergenAuditor}. No Spring context or database.
 */
class AllergenAuditorTest {

    @Test
    void dishWithEveryAllergenTaggedIsClean() {
        final AuditReport report = AllergenAuditor.audit("chickpeas, tahini, pita", List.of("SESAME", "WHEAT"));
        assertTrue(report.clean());
        assertTrue(report.missing().isEmpty());
        assertTrue(report.suggestedTags().isEmpty());
        assertEquals(2, report.hits().size());
    }

    @Test
    void missingTagIsReportedWithTheIngredientThatCausedIt() {
        final AuditReport report = AllergenAuditor.audit("chickpeas, tahini, lemon", List.of());
        assertFalse(report.clean());
        assertEquals(1, report.missing().size());
        final MissingTag gap = report.missing().get(0);
        assertEquals("SESAME", gap.tag());
        assertEquals(List.of("SESAME"), gap.substances());
        assertEquals(List.of("tahini"), gap.evidence());
    }

    @Test
    void substancesUnderTheSameTagAreGroupedTogether() {
        final AuditReport report = AllergenAuditor.audit("cashews, pecans, raisins", List.of());
        assertEquals(1, report.missing().size());
        assertEquals("TREE-NUTS", report.missing().get(0).tag());
        assertEquals(List.of("CASHEW", "PECAN"), report.missing().get(0).substances());
        assertEquals(List.of("cashews", "pecans"), report.missing().get(0).evidence());
    }

    @Test
    void missingTagsFollowTheAppsTagOrder() {
        final AuditReport report = AllergenAuditor.audit("sesame, shrimp, egg, peanuts", null);
        assertEquals(List.of("PEANUTS", "EGGS", "SHELLFISH", "SESAME"), report.suggestedTags());
    }

    @ParameterizedTest
    @CsvSource({
        "whey, DAIRY",
        "butter, Milk",
        "wheat flour, GLUTEN",
        "barley, Gluten",
        "cashews, NUTS",
        "pecans, TREE NUTS",
        "pecans, TREE-NUTS",
        "anchovies, FISH",
        "shrimp, SHELLFISH",
        "calamari, Shellfish",
        "eggs, EGG",
        "soybean oil, SOYA",
        "metabisulfite, SULPHITES"
    })
    void synonymsAndGroupsInTagsCountAsDeclared(final String ingredient, final String tag) {
        assertTrue(AllergenAuditor.audit(ingredient, List.of(tag)).clean(), ingredient + " / " + tag);
    }

    @ParameterizedTest
    @CsvSource({
        "cashews, ALMONDS, TREE-NUTS",
        "barley, WHEAT, GLUTEN",
        "shrimp, FISH, SHELLFISH",
        "anchovies, SHELLFISH, FISH",
        "peanuts, TREE NUTS, PEANUTS"
    })
    void aNarrowerOrDifferentTagDoesNotCoverTheSubstance(final String ingredient, final String tag,
            final String expectedFix) {
        final AuditReport report = AllergenAuditor.audit(ingredient, List.of(tag));
        assertEquals(List.of(expectedFix), report.suggestedTags(), ingredient + " / " + tag);
    }

    @Test
    void mayContainIsAdvisoryAndNeverAMissingTag() {
        final AuditReport report = AllergenAuditor.audit("oats, honey. May contain tree nuts.", List.of());
        assertTrue(report.clean());
        assertEquals(List.of("TREE-NUTS"), report.precautionary());
    }

    @Test
    void mayContainAlreadyDeclaredIsNotRepeated() {
        final AuditReport report = AllergenAuditor.audit("oats. May contain tree nuts.", List.of("TREE NUTS"));
        assertTrue(report.precautionary().isEmpty());
    }

    @Test
    void mayContainForATagThatIsAlreadyMissingIsOnlyReportedAsMissing() {
        final AuditReport report = AllergenAuditor.audit("almonds. May contain walnuts.", List.of());
        assertEquals(List.of("TREE-NUTS"), report.suggestedTags());
        assertTrue(report.precautionary().isEmpty());
    }

    @Test
    void tagsNoIngredientSupportsAreListedButKept() {
        final AuditReport report = AllergenAuditor.audit("rice, carrots", List.of("PEANUTS", "SOY"));
        assertTrue(report.clean());
        assertEquals(List.of("PEANUTS", "SOY"), report.unsupported());
    }

    @Test
    void aPrecautionaryHitSupportsItsTag() {
        final AuditReport report = AllergenAuditor.audit("rice. May contain peanuts.", List.of("PEANUTS"));
        assertTrue(report.unsupported().isEmpty());
    }

    @Test
    void blankAndNullTagsAreIgnored() {
        final AuditReport report = AllergenAuditor.audit("tahini", Arrays.asList(" ", null, "", "SESAME"));
        assertTrue(report.clean());
        assertTrue(report.unsupported().isEmpty());
    }

    @Test
    void noIngredientsMeansNothingToAudit() {
        final AuditReport report = AllergenAuditor.audit(null, List.of("PEANUTS"));
        assertTrue(report.clean());
        assertTrue(report.hits().isEmpty());
        assertEquals(List.of("PEANUTS"), report.unsupported());
    }

    @Test
    void withAddedTagsKeepsExistingTagsAndAppendsNewOnes() {
        final List<String> result = AllergenAuditor.withAddedTags(List.of("DAIRY", "GLUTEN"), List.of("SESAME"));
        assertEquals(List.of("DAIRY", "GLUTEN", "SESAME"), result);
    }

    @Test
    void withAddedTagsSkipsTagsAlreadyPresentInAnotherSpelling() {
        final List<String> result = AllergenAuditor.withAddedTags(List.of("Peanut"), List.of("PEANUTS", "EGGS", "EGGS"));
        assertEquals(List.of("Peanut", "EGGS"), result);
    }

    @Test
    void withAddedTagsHandlesNullAndBlankInput() {
        assertEquals(List.of("SOY"), AllergenAuditor.withAddedTags(null, List.of("SOY", " ")));
        assertEquals(List.of("SOY"), AllergenAuditor.withAddedTags(List.of("SOY"), null));
        assertTrue(AllergenAuditor.withAddedTags(null, null).isEmpty());
    }

    @Test
    void applyingTheSuggestedTagsMakesEveryDishClean() {
        final String[] menu = {
            "Rice noodles, fish sauce (anchovy, salt), crushed peanuts, egg, tamarind, scallions",
            "Romaine, Caesar dressing, croutons, parmesan",
            "Shrimp tempura, soy sauce, wasabi",
            "Enriched flour (wheat flour, niacin), sugar, eggs, whey, sodium caseinate, sulfites",
            "Chickpeas, tahini, lemon juice, garlic, olive oil, pita bread",
            "Mixed greens, candied pecans, goat cheese, dijon vinaigrette",
            "Beer-battered cod, malt vinegar, tartar sauce (mayonnaise, pickles)"
        };
        for (final String ingredients : menu) {
            final List<String> tags = new ArrayList<>(List.of("PEANUTS"));
            final AuditReport before = AllergenAuditor.audit(ingredients, tags);
            final List<String> fixed = AllergenAuditor.withAddedTags(tags, before.suggestedTags());
            final AuditReport after = AllergenAuditor.audit(ingredients, fixed);
            assertTrue(after.clean(), ingredients + " still missing " + after.suggestedTags());
        }
    }
}
