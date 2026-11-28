package FoodSeer.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import FoodSeer.service.AllergenMatcher;

/**
 * Plain unit tests for {@link AllergenLexicon}. No Spring context or database.
 */
class AllergenLexiconTest {

    @Test
    void wordsOfNullOrBlankIsEmpty() {
        assertTrue(AllergenLexicon.words(null).isEmpty());
        assertTrue(AllergenLexicon.words("").isEmpty());
        assertTrue(AllergenLexicon.words("   ").isEmpty());
        assertTrue(AllergenLexicon.words("!!! ...").isEmpty());
    }

    @Test
    void wordsAreUpperCaseWithPunctuationAsSpaces() {
        assertEquals(List.of("ZA", "ATAR"), AllergenLexicon.words("za'atar"));
        assertEquals(List.of("GLUTEN", "FREE", "BREAD"), AllergenLexicon.words("Gluten-Free  bread"));
        assertEquals(List.of("SOY", "SAUCE"), AllergenLexicon.words("  soy\tsauce "));
    }

    @ParameterizedTest
    @CsvSource({
        "PEANUTS, PEANUT",
        "ANCHOVIES, ANCHOVY",
        "WALNUTS, WALNUT",
        "EGGS, EGG",
        "SULFITES, SULFITE",
        "BASS, BASS",
        "COUSCOUS, COUSCOUS",
        "HUMMUS, HUMMUS",
        "SOY, SOY",
        "OATS, OAT"
    })
    void pluralEndingsFollowTheInheritedMatcher(final String word, final String expected) {
        assertEquals(expected, AllergenLexicon.singularize(word));
        assertEquals(AllergenMatcher.normalizeTerm(word), AllergenLexicon.singularize(word));
    }

    @Test
    void everyMenuTagIsOneTheInheritedMatcherUnderstands() {
        for (final String tag : AllergenLexicon.tags()) {
            assertFalse(AllergenMatcher.normalizeTerm(tag).isEmpty(), tag);
        }
        assertEquals(12, AllergenLexicon.tags().size());
    }

    @Test
    void everySubstanceHasAMenuTag() {
        for (final String substance : AllergenLexicon.substances()) {
            final String tag = AllergenLexicon.tagFor(substance);
            assertNotNull(tag, substance);
            assertTrue(AllergenLexicon.tags().contains(tag), substance + " -> " + tag);
        }
    }

    @Test
    void theSuggestedTagReallyDeclaresTheSubstance() {
        // If this failed, applying the auditor's fix would leave the finding open.
        for (final String substance : AllergenLexicon.substances()) {
            final String tag = AllergenLexicon.tagFor(substance);
            assertTrue(AllergenMatcher.foodDeclaresAllergen(List.of(tag), substance), substance + " -> " + tag);
        }
    }

    @Test
    void phraseKeysAreAlreadyNormalized() {
        for (final Map.Entry<String, List<String>> entry : AllergenLexicon.phrases().entrySet()) {
            final String key = entry.getKey();
            assertEquals(String.join(" ", AllergenLexicon.words(key)), key);
            assertNotNull(entry.getValue(), key);
        }
    }

    @Test
    void lookupReturnsSubstancesFalseFriendsAndUnknowns() {
        assertEquals(List.of("SOY", "WHEAT"), AllergenLexicon.substancesOf("SOY SAUCE"));
        assertEquals(List.of(), AllergenLexicon.substancesOf("COCONUT MILK"));
        assertNull(AllergenLexicon.substancesOf("CARROT"));
        assertNull(AllergenLexicon.tagFor("CARROT"));
    }

    @Test
    void longestPhraseCoversThreeWordEntries() {
        assertTrue(AllergenLexicon.longestPhraseWords() >= 3);
        assertNotNull(AllergenLexicon.substancesOf("TEXTURED VEGETABLE PROTEIN"));
        assertNotNull(AllergenLexicon.substancesOf("CREAM OF TARTAR"));
    }

    /** Allergen names seeded by the inherited DataInitializer. */
    private static final List<String> APP_ALLERGENS = List.of("MILK", "LACTOSE", "EGGS", "FISH", "SHELLFISH",
            "TREE-NUTS", "PEANUTS", "WHEAT", "GLUTEN", "SOY", "SESAME", "CORN", "SULFITES", "MUSTARD", "MEAT",
            "BEEF", "PORK", "POULTRY", "GELATIN", "CAFFEINE", "DAIRY");

    @Test
    void everyFixTagIsSpelledLikeTheAppsAllergenList() {
        for (final String tag : AllergenLexicon.tags()) {
            assertTrue(APP_ALLERGENS.contains(tag), tag);
            for (final String applied : AllergenLexicon.tagsToApply(tag)) {
                assertTrue(APP_ALLERGENS.contains(applied), tag + " applies " + applied);
            }
        }
    }

    @Test
    void treeNutsUsesTheHyphenatedSpelling() {
        assertEquals("TREE-NUTS", AllergenLexicon.tagFor("ALMOND"));
        assertEquals("TREE-NUTS", AllergenLexicon.tagFor("TREE NUT"));
    }

    @ParameterizedTest
    @CsvSource({
        "MILK, MILK|DAIRY",
        "WHEAT, WHEAT|GLUTEN",
        "SESAME, SESAME",
        "TREE-NUTS, TREE-NUTS",
        "GLUTEN, GLUTEN"
    })
    void tagsToApplyAddsTheCompanionSpelling(final String tag, final String expected) {
        assertEquals(List.of(expected.split("\\|")), AllergenLexicon.tagsToApply(tag));
    }
}
