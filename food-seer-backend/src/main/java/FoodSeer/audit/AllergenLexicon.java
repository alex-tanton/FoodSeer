package FoodSeer.audit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * The ingredient vocabulary behind the allergen auditor: which ingredient
 * phrases contain which allergen, and which menu tag declares it.
 *
 * Every allergen an entry produces is a "substance" that the inherited
 * {@link FoodSeer.service.AllergenMatcher} already understands, such as
 * MILK, EGG, CASHEW or SHRIMP. That keeps the auditor and trace-back in
 * agreement: a tag that trace-back reads as covering a substance is the same
 * tag the auditor accepts as declaring it.
 *
 * Phrases are stored in the same normalized form the extractor produces:
 * upper case, punctuation as spaces, and plural endings removed. Longer
 * phrases win over shorter ones, so "PEANUT BUTTER" is read as peanut and
 * never as butter, and "COCONUT MILK" (an entry with no substances) is read
 * as no allergen at all.
 */
public final class AllergenLexicon {

    /** Menu tag added when a dish is missing each substance, keyed by substance. */
    private static final Map<String, String> TAG_FOR_SUBSTANCE = new HashMap<>();

    /** Ingredient phrase (normalized) to the substances it contains. */
    private static final Map<String, List<String>> PHRASES = new HashMap<>();

    /**
     * The menu tags the auditor can suggest, spelled exactly as the inherited
     * allergen list (DataInitializer, the Allergen table) spells them. Some
     * inherited pages, such as Quiz.js and PersonalDiet.js, compare tags as
     * plain lower-case strings, so "TREE NUTS" would not match a customer's
     * "TREE-NUTS".
     */
    private static final List<String> TAGS = List.of("PEANUTS", "TREE-NUTS", "MILK", "EGGS", "FISH",
            "SHELLFISH", "WHEAT", "GLUTEN", "SOY", "SESAME", "MUSTARD", "SULFITES");

    /**
     * Tags added together when a fix is accepted. The inherited menu tags milk
     * dishes with both MILK and DAIRY, and wheat dishes with both WHEAT and
     * GLUTEN, because customers can pick either name; exact-string filters only
     * catch the dish when it carries the name the customer picked.
     */
    private static final Map<String, List<String>> TAGS_TO_APPLY = Map.of(
            "MILK", List.of("MILK", "DAIRY"),
            "WHEAT", List.of("WHEAT", "GLUTEN"));

    /** Number of words in the longest phrase, so the extractor knows how far to look. */
    private static int longestPhraseWords = 1;

    static {
        tag("PEANUTS", "PEANUT");
        tag("TREE-NUTS", "TREE NUT", "NUT", "ALMOND", "WALNUT", "CASHEW", "PECAN", "PISTACHIO", "HAZELNUT",
                "MACADAMIA", "BRAZIL NUT", "PINE NUT", "CHESTNUT");
        tag("MILK", "MILK");
        tag("EGGS", "EGG");
        tag("FISH", "FISH", "ANCHOVY", "SALMON", "TUNA", "COD", "TROUT", "TILAPIA", "HALIBUT", "HADDOCK",
                "SARDINE", "MACKEREL", "BASS", "SNAPPER");
        tag("SHELLFISH", "SHELLFISH", "CRUSTACEAN", "MOLLUSK", "SHRIMP", "CRAB", "LOBSTER", "CRAYFISH", "CLAM",
                "OYSTER", "MUSSEL", "SCALLOP", "SQUID");
        tag("WHEAT", "WHEAT");
        tag("GLUTEN", "GLUTEN", "BARLEY", "RYE");
        tag("SOY", "SOY");
        tag("SESAME", "SESAME");
        tag("MUSTARD", "MUSTARD");
        tag("SULFITES", "SULFITE");

        // Milk
        phrase("MILK", "MILK");
        phrase("DAIRY", "MILK");
        phrase("BUTTER", "MILK");
        phrase("BUTTERMILK", "MILK");
        phrase("BUTTERFAT", "MILK");
        phrase("MILKFAT", "MILK");
        phrase("MILK SOLID", "MILK");
        phrase("CREAM", "MILK");
        phrase("CREME FRAICHE", "MILK");
        phrase("CHEESE", "MILK");
        phrase("YOGURT", "MILK");
        phrase("YOGHURT", "MILK");
        phrase("WHEY", "MILK");
        phrase("CASEIN", "MILK");
        phrase("CASEINATE", "MILK");
        phrase("LACTOSE", "MILK");
        phrase("LACTALBUMIN", "MILK");
        phrase("GHEE", "MILK");
        phrase("CURD", "MILK");
        phrase("KEFIR", "MILK");
        phrase("PANEER", "MILK");
        phrase("RICOTTA", "MILK");
        phrase("MOZZARELLA", "MILK");
        phrase("PARMESAN", "MILK");
        phrase("PARMIGIANO", "MILK");
        phrase("PECORINO", "MILK");
        phrase("CHEDDAR", "MILK");
        phrase("FETA", "MILK");
        phrase("GOUDA", "MILK");
        phrase("BRIE", "MILK");
        phrase("CAMEMBERT", "MILK");
        phrase("PROVOLONE", "MILK");
        phrase("MASCARPONE", "MILK");
        phrase("GRUYERE", "MILK");
        phrase("HALLOUMI", "MILK");
        phrase("QUESO", "MILK");
        phrase("GELATO", "MILK");
        phrase("BECHAMEL", "MILK");
        phrase("ALFREDO", "MILK");
        phrase("TZATZIKI", "MILK");
        phrase("RAITA", "MILK");
        phrase("DULCE DE LECHE", "MILK");

        // Egg
        phrase("EGG", "EGG");
        phrase("ALBUMEN", "EGG");
        phrase("ALBUMIN", "EGG");
        phrase("OVALBUMIN", "EGG");
        phrase("LYSOZYME", "EGG");
        phrase("MAYONNAISE", "EGG");
        phrase("MAYO", "EGG");
        phrase("AIOLI", "EGG");
        phrase("MERINGUE", "EGG");
        phrase("HOLLANDAISE", "EGG", "MILK");
        phrase("BEARNAISE", "EGG", "MILK");
        phrase("EGGNOG", "EGG", "MILK");
        phrase("CUSTARD", "EGG", "MILK");

        // Soy
        phrase("SOY", "SOY");
        phrase("SOYA", "SOY");
        phrase("SOYBEAN", "SOY");
        phrase("SOY SAUCE", "SOY", "WHEAT");
        phrase("SHOYU", "SOY", "WHEAT");
        phrase("TAMARI", "SOY");
        phrase("TOFU", "SOY");
        phrase("BEAN CURD", "SOY");
        phrase("TEMPEH", "SOY");
        phrase("EDAMAME", "SOY");
        phrase("MISO", "SOY");
        phrase("NATTO", "SOY");
        phrase("TEXTURED VEGETABLE PROTEIN", "SOY");
        phrase("TVP", "SOY");

        // Sesame
        phrase("SESAME", "SESAME");
        phrase("TAHINI", "SESAME");
        phrase("TAHINA", "SESAME");
        phrase("BENNE", "SESAME");
        phrase("HALVA", "SESAME");
        phrase("HALVAH", "SESAME");
        phrase("GOMASIO", "SESAME");
        phrase("ZAATAR", "SESAME");
        phrase("ZA ATAR", "SESAME");

        // Peanut
        phrase("PEANUT", "PEANUT");
        phrase("GROUNDNUT", "PEANUT");
        phrase("GROUND NUT", "PEANUT");
        phrase("ARACHIS", "PEANUT");
        phrase("MONKEY NUT", "PEANUT");
        phrase("SATAY", "PEANUT");

        // Tree nuts
        phrase("TREE NUT", "TREE NUT");
        phrase("NUT", "NUT");
        phrase("ALMOND", "ALMOND");
        phrase("MARZIPAN", "ALMOND");
        phrase("FRANGIPANE", "ALMOND");
        phrase("WALNUT", "WALNUT");
        phrase("CASHEW", "CASHEW");
        phrase("PECAN", "PECAN");
        phrase("PISTACHIO", "PISTACHIO");
        phrase("HAZELNUT", "HAZELNUT");
        phrase("FILBERT", "HAZELNUT");
        phrase("GIANDUJA", "HAZELNUT");
        phrase("NUTELLA", "HAZELNUT");
        phrase("MACADAMIA", "MACADAMIA");
        phrase("BRAZIL NUT", "BRAZIL NUT");
        phrase("PINE NUT", "PINE NUT");
        phrase("PIGNOLI", "PINE NUT");
        phrase("PESTO", "PINE NUT", "MILK");
        phrase("CHESTNUT", "CHESTNUT");
        phrase("PRALINE", "TREE NUT");

        // Fish
        phrase("FISH", "FISH");
        phrase("FISH SAUCE", "FISH");
        phrase("NUOC MAM", "FISH");
        phrase("ANCHOVY", "ANCHOVY");
        phrase("WORCESTERSHIRE", "ANCHOVY");
        phrase("CAESAR", "ANCHOVY", "EGG", "MILK");
        phrase("SALMON", "SALMON");
        phrase("TUNA", "TUNA");
        phrase("COD", "COD");
        phrase("TROUT", "TROUT");
        phrase("TILAPIA", "TILAPIA");
        phrase("HALIBUT", "HALIBUT");
        phrase("HADDOCK", "HADDOCK");
        phrase("SARDINE", "SARDINE");
        phrase("MACKEREL", "MACKEREL");
        phrase("BASS", "BASS");
        phrase("SNAPPER", "SNAPPER");
        phrase("POLLOCK", "FISH");
        phrase("CATFISH", "FISH");
        phrase("SWORDFISH", "FISH");
        phrase("MAHI", "FISH");
        phrase("BONITO", "FISH");
        phrase("DASHI", "FISH");
        phrase("KATSUOBUSHI", "FISH");
        phrase("SURIMI", "FISH");
        phrase("IMITATION CRAB", "FISH");
        phrase("ROE", "FISH");
        phrase("CAVIAR", "FISH");

        // Shellfish
        phrase("SHELLFISH", "SHELLFISH");
        phrase("CRUSTACEAN", "CRUSTACEAN");
        phrase("MOLLUSK", "MOLLUSK");
        phrase("MOLLUSC", "MOLLUSK");
        phrase("SHRIMP", "SHRIMP");
        phrase("PRAWN", "SHRIMP");
        phrase("SCAMPI", "SHRIMP");
        phrase("CRAB", "CRAB");
        phrase("LOBSTER", "LOBSTER");
        phrase("LANGOUSTINE", "LOBSTER");
        phrase("CRAYFISH", "CRAYFISH");
        phrase("CRAWFISH", "CRAYFISH");
        phrase("KRILL", "CRUSTACEAN");
        phrase("CLAM", "CLAM");
        phrase("OYSTER", "OYSTER");
        phrase("OYSTER SAUCE", "OYSTER");
        phrase("MUSSEL", "MUSSEL");
        phrase("SCALLOP", "SCALLOP");
        phrase("SQUID", "SQUID");
        phrase("CALAMARI", "SQUID");
        phrase("OCTOPUS", "MOLLUSK");

        // Wheat
        phrase("WHEAT", "WHEAT");
        phrase("FLOUR", "WHEAT");
        phrase("SEMOLINA", "WHEAT");
        phrase("DURUM", "WHEAT");
        phrase("SPELT", "WHEAT");
        phrase("FARRO", "WHEAT");
        phrase("KAMUT", "WHEAT");
        phrase("EINKORN", "WHEAT");
        phrase("EMMER", "WHEAT");
        phrase("TRITICALE", "WHEAT");
        phrase("BULGUR", "WHEAT");
        phrase("COUSCOUS", "WHEAT");
        phrase("SEITAN", "WHEAT");
        phrase("PANKO", "WHEAT");
        phrase("BREAD", "WHEAT");
        phrase("BREADCRUMB", "WHEAT");
        phrase("BREAD CRUMB", "WHEAT");
        phrase("CROUTON", "WHEAT");
        phrase("PASTA", "WHEAT");
        phrase("SPAGHETTI", "WHEAT");
        phrase("LINGUINE", "WHEAT");
        phrase("FETTUCCINE", "WHEAT");
        phrase("PENNE", "WHEAT");
        phrase("MACARONI", "WHEAT");
        phrase("LASAGNA", "WHEAT");
        phrase("ORZO", "WHEAT");
        phrase("RAVIOLI", "WHEAT");
        phrase("TORTELLINI", "WHEAT");
        phrase("UDON", "WHEAT");
        phrase("RAMEN", "WHEAT");
        phrase("NAAN", "WHEAT");
        phrase("PITA", "WHEAT");
        phrase("BAGEL", "WHEAT");
        phrase("CROISSANT", "WHEAT", "MILK");
        phrase("BRIOCHE", "WHEAT", "EGG", "MILK");
        phrase("BUN", "WHEAT");
        phrase("CRACKER", "WHEAT");
        phrase("PASTRY", "WHEAT");
        phrase("PHYLLO", "WHEAT");
        phrase("FILO", "WHEAT");
        phrase("WONTON", "WHEAT");
        phrase("TEMPURA", "WHEAT", "EGG");
        phrase("ROUX", "WHEAT", "MILK");

        // Gluten grains other than wheat
        phrase("GLUTEN", "GLUTEN");
        phrase("BARLEY", "BARLEY");
        phrase("MALT", "BARLEY");
        phrase("MALTED", "BARLEY");
        phrase("BEER", "BARLEY");
        phrase("RYE", "RYE");

        // Mustard
        phrase("MUSTARD", "MUSTARD");
        phrase("DIJON", "MUSTARD");

        // Sulfites
        phrase("SULFITE", "SULFITE");
        phrase("SULPHITE", "SULFITE");
        phrase("BISULFITE", "SULFITE");
        phrase("METABISULFITE", "SULFITE");
        phrase("SULFUR DIOXIDE", "SULFITE");
        phrase("SULPHUR DIOXIDE", "SULFITE");

        // Plant milks, butters and flours: the base ingredient decides.
        phrase("PEANUT BUTTER", "PEANUT");
        phrase("PEANUT FLOUR", "PEANUT");
        phrase("PEANUT OIL", "PEANUT");
        phrase("ALMOND MILK", "ALMOND");
        phrase("ALMOND BUTTER", "ALMOND");
        phrase("ALMOND FLOUR", "ALMOND");
        phrase("CASHEW MILK", "CASHEW");
        phrase("CASHEW BUTTER", "CASHEW");
        phrase("CASHEW CREAM", "CASHEW");
        phrase("SOY MILK", "SOY");
        phrase("SOY FLOUR", "SOY");
        phrase("SESAME OIL", "SESAME");
        phrase("NUT MILK", "NUT");
        phrase("NUT BUTTER", "NUT");
        phrase("SOY BUTTER", "SOY");
        phrase("SOY YOGURT", "SOY");
        phrase("ALMOND YOGURT", "ALMOND");
        phrase("CASHEW CHEESE", "CASHEW");
        phrase("HOISIN", "SOY");
        phrase("TERIYAKI", "SOY", "WHEAT");

        // False friends: contain an allergen word but no allergen.
        none("COCONUT MILK");
        none("COCONUT CREAM");
        none("COCONUT BUTTER");
        none("COCONUT FLOUR");
        none("COCOA BUTTER");
        none("CACAO BUTTER");
        none("SHEA BUTTER");
        none("APPLE BUTTER");
        none("BUTTER BEAN");
        none("CREAM OF TARTAR");
        none("OAT MILK");
        none("RICE MILK");
        none("HEMP MILK");
        none("BUCKWHEAT");
        none("BUCKWHEAT FLOUR");
        none("WATER CHESTNUT");
        none("RICE FLOUR");
        none("CORN FLOUR");
        none("CHICKPEA FLOUR");
        none("GRAM FLOUR");
        none("OAT FLOUR");
        none("POTATO FLOUR");
        none("TAPIOCA FLOUR");
        none("CASSAVA FLOUR");
        none("SORGHUM FLOUR");
        none("MILLET FLOUR");
        none("RICE PASTA");
        none("CORN PASTA");
        none("CHICKPEA PASTA");
        none("LENTIL PASTA");
        none("OYSTER MUSHROOM");
        none("CRAB APPLE");
        none("VEGAN CHEESE");
        none("VEGAN BUTTER");
        none("VEGAN MAYO");
        none("VEGAN MAYONNAISE");
        none("PLANT BASED CHEESE");
        none("PLANT BASED BUTTER");
        none("PLANT BASED MILK");
        none("SUNFLOWER BUTTER");
        none("SEED BUTTER");
        none("COCONUT YOGURT");
        none("OAT CREAM");
        none("EGG REPLACER");
    }

    /** Utility class, not meant to be created. */
    private AllergenLexicon() {
        // prevent instantiation
    }

    /**
     * Records which menu tag declares each substance.
     *
     * @param tag
     *            the menu tag, such as "TREE-NUTS"
     * @param substances
     *            the substances that tag stands for
     */
    private static void tag(final String tag, final String... substances) {
        for (final String substance : substances) {
            TAG_FOR_SUBSTANCE.put(substance, tag);
        }
    }

    /**
     * Records an ingredient phrase and the substances it contains.
     *
     * @param rawPhrase
     *            the phrase, for example "SOY SAUCE"
     * @param substances
     *            substances in that ingredient; none for a false friend
     */
    private static void phrase(final String rawPhrase, final String... substances) {
        final List<String> words = words(rawPhrase);
        final String key = String.join(" ", words);
        final List<String> list = new ArrayList<>();
        for (final String substance : substances) {
            if (!TAG_FOR_SUBSTANCE.containsKey(substance)) {
                throw new IllegalStateException("No menu tag for substance " + substance);
            }
            list.add(substance);
        }
        PHRASES.put(key, Collections.unmodifiableList(list));
        if (words.size() > longestPhraseWords) {
            longestPhraseWords = words.size();
        }
    }

    /**
     * Records a false friend: a phrase that names an allergen word but
     * contains no allergen.
     *
     * @param rawPhrase
     *            the phrase, for example "COCONUT MILK"
     */
    private static void none(final String rawPhrase) {
        phrase(rawPhrase);
    }

    /**
     * Splits text into normalized words: upper case, anything other than a
     * letter or digit treated as a space, and plural endings removed with the
     * same rule the inherited AllergenMatcher uses.
     *
     * @param text
     *            any text, may be null
     * @return the normalized words in order; empty for null or blank text
     */
    public static List<String> words(final String text) {
        final List<String> result = new ArrayList<>();
        if (text == null) {
            return result;
        }
        final String lettersOnly = text.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", " ").trim();
        if (lettersOnly.isEmpty()) {
            return result;
        }
        for (final String word : lettersOnly.split(" ")) {
            if (!word.isEmpty()) {
                result.add(singularize(word));
            }
        }
        return result;
    }

    /**
     * Removes a plural ending from one upper case word. Same rule as
     * AllergenMatcher: words ending in SS or US (BASS, COUSCOUS) are kept.
     *
     * @param word
     *            an upper case word
     * @return the word without a plural ending
     */
    static String singularize(final String word) {
        if (word.length() > 4 && word.endsWith("IES")) {
            return word.substring(0, word.length() - 3) + "Y";
        }
        if (word.length() > 3 && word.endsWith("S") && !word.endsWith("SS") && !word.endsWith("US")) {
            return word.substring(0, word.length() - 1);
        }
        return word;
    }

    /**
     * Looks up a normalized phrase.
     *
     * @param normalizedPhrase
     *            words already passed through {@link #words(String)}, joined
     *            with single spaces
     * @return the substances it contains (empty for a false friend), or null
     *         when the phrase is not in the lexicon
     */
    public static List<String> substancesOf(final String normalizedPhrase) {
        return PHRASES.get(normalizedPhrase);
    }

    /**
     * Gives the menu tag that declares a substance.
     *
     * @param substance
     *            a substance produced by this lexicon, such as "CASHEW"
     * @return the menu tag, such as "TREE-NUTS", or null for an unknown
     *         substance
     */
    public static String tagFor(final String substance) {
        return TAG_FOR_SUBSTANCE.get(substance);
    }

    /**
     * Gives every tag to add when staff accept a missing tag.
     *
     * @param tag
     *            a tag from {@link #tags()}, such as "MILK"
     * @return the tag plus its companion spellings, such as ["MILK", "DAIRY"];
     *         just the tag itself when it has none
     */
    public static List<String> tagsToApply(final String tag) {
        final List<String> companions = TAGS_TO_APPLY.get(tag);
        if (companions != null) {
            return companions;
        }
        return List.of(tag);
    }

    /**
     * @return the menu tags the auditor can suggest, in the app's order
     */
    public static List<String> tags() {
        return TAGS;
    }

    /**
     * @return every substance a lexicon phrase can produce, sorted
     */
    public static Set<String> substances() {
        final Set<String> all = new TreeSet<>();
        for (final List<String> list : PHRASES.values()) {
            all.addAll(list);
        }
        return all;
    }

    /**
     * @return every phrase in the lexicon with its substances, for tests and
     *         the eval report
     */
    public static Map<String, List<String>> phrases() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(PHRASES));
    }

    /**
     * @return the number of words in the longest phrase
     */
    public static int longestPhraseWords() {
        return longestPhraseWords;
    }
}
