package FoodSeer.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Plain unit tests for {@link IngredientAllergenExtractor}. No Spring context
 * or database.
 */
class IngredientAllergenExtractorTest {

    /** Substances found, in order, ignoring evidence and precaution. */
    private static List<String> substances(final String text) {
        final List<String> result = new ArrayList<>();
        for (final AllergenHit hit : IngredientAllergenExtractor.extract(text)) {
            if (!result.contains(hit.substance())) {
                result.add(hit.substance());
            }
        }
        return result;
    }

    @Test
    void nullOrBlankTextHasNoHits() {
        assertTrue(IngredientAllergenExtractor.extract(null).isEmpty());
        assertTrue(IngredientAllergenExtractor.extract("").isEmpty());
        assertTrue(IngredientAllergenExtractor.extract("   \n ").isEmpty());
    }

    @Test
    void ingredientsWithNoAllergenHaveNoHits() {
        assertTrue(IngredientAllergenExtractor.extract("Rice, carrots, onion, garlic, olive oil, salt").isEmpty());
    }

    @ParameterizedTest
    @CsvSource({
        "whole milk, MILK",
        "unsalted butter, MILK",
        "sodium caseinate, MILK",
        "whey protein, MILK",
        "grated parmesan, MILK",
        "ghee, MILK",
        "egg yolks, EGG",
        "mayonnaise, EGG",
        "albumen, EGG",
        "tofu, SOY",
        "edamame, SOY",
        "white miso, SOY",
        "tahini, SESAME",
        "toasted sesame seeds, SESAME",
        "za'atar, SESAME",
        "roasted peanuts, PEANUT",
        "arachis oil, PEANUT",
        "cashews, CASHEW",
        "pignoli, PINE NUT",
        "marzipan, ALMOND",
        "anchovies, ANCHOVY",
        "Worcestershire sauce, ANCHOVY",
        "bonito flakes, FISH",
        "prawns, SHRIMP",
        "calamari, SQUID",
        "octopus, MOLLUSK",
        "semolina, WHEAT",
        "panko breadcrumbs, WHEAT",
        "malt vinegar, BARLEY",
        "rye, RYE",
        "dijon, MUSTARD",
        "sodium metabisulfite, SULFITE"
    })
    void eachIngredientMapsToItsSubstance(final String ingredient, final String expected) {
        assertEquals(List.of(expected), substances(ingredient));
    }

    @Test
    void oneIngredientCanHoldSeveralAllergens() {
        assertEquals(List.of("SOY", "WHEAT"), substances("soy sauce"));
        assertEquals(List.of("ANCHOVY", "EGG", "MILK"), substances("Caesar dressing"));
        assertEquals(List.of("EGG", "MILK"), substances("vanilla custard"));
    }

    @Test
    void longestPhraseWins() {
        assertEquals(List.of("PEANUT"), substances("peanut butter"));
        assertEquals(List.of("ALMOND"), substances("almond milk"));
        assertEquals(List.of("CASHEW"), substances("cashew cream"));
        assertEquals(List.of("FISH"), substances("imitation crab"));
        assertEquals(List.of("OYSTER"), substances("oyster sauce"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "coconut milk", "cocoa butter", "shea butter", "apple butter", "butter beans", "cream of tartar",
        "oat milk", "buckwheat flour", "water chestnuts", "rice flour", "chickpea pasta", "oyster mushrooms",
        "nutmeg", "butternut squash", "eggplant", "crab apple"
    })
    void falseFriendsAreNotAllergens(final String ingredient) {
        assertTrue(IngredientAllergenExtractor.extract(ingredient).isEmpty(), ingredient);
    }

    @Test
    void freeAfterAnAllergenCancelsItAndWhatItCovers() {
        assertTrue(substances("gluten-free bread").isEmpty());
        assertTrue(substances("dairy-free cheese").isEmpty());
        assertTrue(substances("nut-free pesto").contains("MILK"));
        assertFalse(substances("nut-free pesto").contains("PINE NUT"));
    }

    @Test
    void noNonOrWithoutBeforeAnAllergenCancelsIt() {
        assertTrue(substances("non-dairy creamer").isEmpty());
        assertTrue(substances("no egg").isEmpty());
        assertTrue(substances("vegan mayo without egg").isEmpty(),
                "the negation also cancels the egg that mayo would normally bring");
    }

    @Test
    void negationOnlyCancelsTheAllergenItNames() {
        assertEquals(List.of("SOY"), substances("non-GMO soy"));
        assertEquals(List.of("ALMOND"), substances("peanut-free almond butter"));
    }

    @Test
    void negationStaysInsideItsOwnPhrase() {
        assertEquals(List.of("MILK"), substances("non-dairy creamer (sodium caseinate)"));
        assertEquals(List.of("WHEAT"), substances("gluten-free oats, wheat flour"));
    }

    @Test
    void bracketedSubIngredientsAreRead() {
        assertEquals(List.of("FISH", "ANCHOVY"), substances("fish sauce (anchovy extract, salt)"));
        assertEquals(List.of("WHEAT"), substances("enriched flour [wheat flour, niacin, iron]"));
    }

    @Test
    void mayContainStatementsArePrecautionary() {
        final List<AllergenHit> hits = IngredientAllergenExtractor.extract("Oats, honey. May contain tree nuts and milk.");
        assertEquals(2, hits.size());
        for (final AllergenHit hit : hits) {
            assertTrue(hit.precautionary(), hit.toString());
        }
        assertEquals("TREE NUT", hits.get(0).substance());
        assertEquals("MILK", hits.get(1).substance());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "Rice. Processed in a facility that also processes sesame.",
        "Rice. Manufactured on shared equipment with sesame.",
        "Rice. Fried in a shared fryer with sesame.",
        "Rice. Traces of sesame.",
        "Rice, may also contain sesame"
    })
    void sharedEquipmentWordingIsPrecautionary(final String text) {
        final List<AllergenHit> hits = IngredientAllergenExtractor.extract(text);
        assertEquals(1, hits.size(), text);
        assertEquals("SESAME", hits.get(0).substance());
        assertTrue(hits.get(0).precautionary(), text);
    }

    @Test
    void ingredientsBeforeTheMarkerInTheSameSentenceAreNotPrecautionary() {
        final List<AllergenHit> hits = IngredientAllergenExtractor.extract("Wheat flour, may contain soy");
        assertEquals(2, hits.size());
        assertEquals("WHEAT", hits.get(0).substance());
        assertFalse(hits.get(0).precautionary());
        assertEquals("SOY", hits.get(1).substance());
        assertTrue(hits.get(1).precautionary());
    }

    @Test
    void madeWithIsAnIngredientNotAPrecaution() {
        final List<AllergenHit> hits = IngredientAllergenExtractor.extract("Made with real butter");
        assertEquals(1, hits.size());
        assertFalse(hits.get(0).precautionary());
    }

    @Test
    void evidenceKeepsTheTextAsTyped() {
        final List<AllergenHit> hits = IngredientAllergenExtractor.extract("Chickpeas,   Tahini  , lemon");
        assertEquals(1, hits.size());
        assertEquals("Tahini", hits.get(0).evidence());
        assertEquals("SESAME", hits.get(0).tag());
    }

    @Test
    void hitsCarryTheMenuTagThatDeclaresThem() {
        final List<AllergenHit> hits = IngredientAllergenExtractor.extract("pecans, shrimp, barley");
        assertEquals("TREE-NUTS", hits.get(0).tag());
        assertEquals("SHELLFISH", hits.get(1).tag());
        assertEquals("GLUTEN", hits.get(2).tag());
    }

    @Test
    void repeatsOfTheSamePhraseAreReportedOnce() {
        assertEquals(1, IngredientAllergenExtractor.extract("milk, milk, MILK").size());
        assertEquals(1, IngredientAllergenExtractor.extract("mahi mahi").size());
    }

    @Test
    void theSameSubstanceInDifferentPhrasesIsReportedPerPhrase() {
        final List<AllergenHit> hits = IngredientAllergenExtractor.extract("butter, cream");
        assertEquals(2, hits.size());
        assertEquals("butter", hits.get(0).evidence());
        assertEquals("cream", hits.get(1).evidence());
    }

    @Test
    void hitsKeepTheOrderOfTheIngredientList() {
        assertEquals(List.of("SESAME", "WHEAT", "EGG"), substances("tahini, pita, egg"));
    }

    @Test
    void andOrAmpersandAndSlashSplitPhrases() {
        assertEquals(List.of("SOY", "SESAME", "PEANUT", "MILK"),
                substances("soybean and/or sesame oil & peanuts or cream"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "Free from peanuts and tree nuts",
        "Free of gluten, dairy & eggs",
        "Does not contain eggs",
        "Contains no milk or soy",
        "Made without wheat or barley"
    })
    void freeFromStatementsYieldNothing(final String text) {
        assertTrue(IngredientAllergenExtractor.extract(text).isEmpty(), text);
    }

    @Test
    void ingredientsBeforeAFreeFromStatementStillCount() {
        assertEquals(List.of("ALMOND"), substances("Almond flour, honey, free from peanuts"));
    }

    @Test
    void aPrecautionAfterAFreeFromStatementStillCounts() {
        final List<AllergenHit> hits = IngredientAllergenExtractor.extract(
                "Rice, free from peanuts, may contain sesame");
        assertEquals(1, hits.size());
        assertEquals("SESAME", hits.get(0).substance());
        assertTrue(hits.get(0).precautionary());
    }

    @Test
    void aFreeFromStatementAfterAPrecautionEndsIt() {
        final List<AllergenHit> hits = IngredientAllergenExtractor.extract(
                "Rice, may contain sesame, free from peanuts");
        assertEquals(1, hits.size());
        assertEquals("SESAME", hits.get(0).substance());
        assertTrue(hits.get(0).precautionary());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "vegan cheese", "vegan butter", "vegan mayo", "plant-based butter", "plant based milk",
        "sunflower butter", "coconut yogurt", "oat cream", "egg replacer"
    })
    void plantBasedAlternativesAreNotAllergens(final String ingredient) {
        assertTrue(IngredientAllergenExtractor.extract(ingredient).isEmpty(), ingredient);
    }

    @Test
    void plantMilksAndButtersKeepTheirBaseAllergen() {
        assertEquals(List.of("NUT"), substances("nut milk"));
        assertEquals(List.of("NUT"), substances("mixed nut butter"));
        assertEquals(List.of("SOY"), substances("soy yogurt"));
        assertEquals(List.of("CASHEW"), substances("cashew cheese"));
    }

    @Test
    void asianSaucesCarryTheirHiddenAllergens() {
        assertEquals(List.of("SOY"), substances("hoisin sauce"));
        assertEquals(List.of("SOY", "WHEAT"), substances("teriyaki glaze"));
        assertEquals(List.of("FISH"), substances("fish sauce"));
        assertEquals(List.of("OYSTER"), substances("oyster sauce"));
    }

    @Test
    void containsStatementsAreReadAsIngredients() {
        assertEquals(List.of("WHEAT", "MILK", "SOY"),
                substances("INGREDIENTS: Enriched flour, sugar. CONTAINS: MILK, WHEAT, SOY."));
    }

    @Test
    void wordsInsideOtherWordsDoNotMatch() {
        assertTrue(IngredientAllergenExtractor.extract("doughnut glaze, codex, eggless batter").isEmpty());
    }
}
