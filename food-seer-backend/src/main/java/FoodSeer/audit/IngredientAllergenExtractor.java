package FoodSeer.audit;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import FoodSeer.service.AllergenMatcher;

/**
 * Reads a free-text ingredient list, such as "Rice noodles, fish sauce
 * (anchovy, salt), crushed peanuts. May contain sesame.", and reports every
 * allergen it contains, with the phrase that gave it away.
 *
 * How the text is read:
 * <ol>
 * <li>It is cut into sentences. In each sentence, everything from a
 * precautionary marker on ("may contain", "traces of", "processed in a
 * facility", "shared equipment") is precautionary.</li>
 * <li>Each part is cut into ingredient phrases at commas, semicolons, colons,
 * brackets, "and", "or", "&amp;" and "/". Sub-ingredients in brackets become
 * phrases of their own.</li>
 * <li>Each phrase is normalized the way the inherited AllergenMatcher
 * normalizes terms, then scanned left to right for the longest lexicon phrase
 * at each position. "PEANUT BUTTER" beats "BUTTER", and "COCONUT MILK"
 * (a false friend) stops "MILK" from matching.</li>
 * <li>From a "free from", "free of", "does not contain", "contains no" or
 * "made without" marker to the end of the sentence (or the next
 * precautionary marker), the text lists allergens the dish does not have and
 * yields nothing.</li>
 * <li>An allergen followed by "free", or preceded by "no", "non" or
 * "without", is a negation. It removes that allergen, and everything the
 * inherited matcher says it covers, from the rest of the phrase. So
 * "gluten-free bread" yields no wheat, while "non-GMO soy" still yields
 * soy.</li>
 * </ol>
 */
public final class IngredientAllergenExtractor {

    /** Start of a precautionary statement inside a sentence. */
    private static final Pattern PRECAUTIONARY = Pattern.compile(
            "\\b(may\\s+(also\\s+)?contain|traces?\\s+of"
                    + "|(processed|manufactured|produced|made|packed|prepared|fried|cooked)\\s+(in|on)\\s+(a\\s+|the\\s+)?"
                    + "(facility|plant|kitchen|shared|same|common|equipment|line|fryer)"
                    + "|shared\\s+(equipment|facility|fryer|kitchen|line)"
                    + "|same\\s+(equipment|facility|fryer|kitchen|line)|cross[\\s-]+contact)",
            Pattern.CASE_INSENSITIVE);

    /**
     * Start of a "free from" statement inside a sentence. The rest of the
     * sentence names allergens the dish does not have, so it yields no hits.
     */
    private static final Pattern FREE_FROM = Pattern.compile(
            "\\b(free\\s+(from|of)|does\\s+not\\s+contain|do\\s+not\\s+contain|contains\\s+no|made\\s+without)\\b",
            Pattern.CASE_INSENSITIVE);

    /** Where a sentence ends. */
    private static final Pattern SENTENCE_END = Pattern.compile("[.!?\\n\\r]+");

    /** Where one ingredient phrase ends and the next begins. */
    private static final Pattern PHRASE_BREAK = Pattern.compile(
            "[,;:()\\[\\]{}*]|\\band\\b|\\bor\\b|&|/", Pattern.CASE_INSENSITIVE);

    /** Words before an allergen that negate it. */
    private static final Set<String> NEGATE_BEFORE = Set.of("NO", "NON", "WITHOUT");

    /** Word after an allergen that negates it. */
    private static final String NEGATE_AFTER = "FREE";

    /** Utility class, not meant to be created. */
    private IngredientAllergenExtractor() {
        // prevent instantiation
    }

    /**
     * Finds every allergen in an ingredient list.
     *
     * @param ingredientsText
     *            the ingredient list as staff typed it; may be null or blank
     * @return one hit per distinct (substance, phrase, precautionary) in the
     *         order they appear; empty when nothing is found
     */
    public static List<AllergenHit> extract(final String ingredientsText) {
        final List<AllergenHit> hits = new ArrayList<>();
        if (ingredientsText == null || ingredientsText.trim().isEmpty()) {
            return hits;
        }
        final Set<String> seen = new LinkedHashSet<>();
        for (final String sentence : SENTENCE_END.split(ingredientsText)) {
            readSentence(sentence, hits, seen);
        }
        return hits;
    }

    /**
     * Reads one sentence. The text before the first marker is ingredients.
     * From a precautionary marker on, the text is precautionary. From a
     * "free from" marker on, the text is skipped until the next precautionary
     * marker, because it lists allergens the dish does not contain.
     *
     * @param sentence
     *            one sentence of the ingredient list
     * @param hits
     *            where hits are added
     * @param seen
     *            keys of hits already added, to skip duplicates
     */
    private static void readSentence(final String sentence, final List<AllergenHit> hits, final Set<String> seen) {
        final Matcher freeFrom = FREE_FROM.matcher(sentence);
        final Matcher precaution = PRECAUTIONARY.matcher(sentence);
        final int freeStart = freeFrom.find() ? freeFrom.start() : -1;
        final int precautionStart = precaution.find() ? precaution.start() : -1;

        if (freeStart < 0 && precautionStart < 0) {
            readPart(sentence, false, hits, seen);
            return;
        }
        if (freeStart < 0) {
            readPart(sentence.substring(0, precautionStart), false, hits, seen);
            readPart(sentence.substring(precautionStart), true, hits, seen);
            return;
        }
        if (precautionStart < 0) {
            readPart(sentence.substring(0, freeStart), false, hits, seen);
            return;
        }
        if (precautionStart < freeStart) {
            readPart(sentence.substring(0, precautionStart), false, hits, seen);
            readPart(sentence.substring(precautionStart, freeStart), true, hits, seen);
            return;
        }
        readPart(sentence.substring(0, freeStart), false, hits, seen);
        readPart(sentence.substring(precautionStart), true, hits, seen);
    }

    /**
     * Reads one part of a sentence phrase by phrase.
     *
     * @param part
     *            the text
     * @param precautionary
     *            whether this part is a "may contain" statement
     * @param hits
     *            where hits are added
     * @param seen
     *            keys of hits already added, to skip duplicates
     */
    private static void readPart(final String part, final boolean precautionary, final List<AllergenHit> hits,
            final Set<String> seen) {
        for (final String rawPhrase : PHRASE_BREAK.split(part)) {
            final String evidence = rawPhrase.trim().replaceAll("\\s+", " ");
            if (evidence.isEmpty()) {
                continue;
            }
            for (final String substance : substancesIn(evidence)) {
                final String key = substance + "|" + evidence.toLowerCase(Locale.ROOT) + "|" + precautionary;
                if (seen.add(key)) {
                    hits.add(new AllergenHit(substance, AllergenLexicon.tagFor(substance), evidence,
                            precautionary));
                }
            }
        }
    }

    /**
     * Finds the substances in one ingredient phrase, after negations.
     *
     * @param phrase
     *            one ingredient phrase, such as "gluten-free oats"
     * @return the substances it contains, in order, without duplicates
     */
    static List<String> substancesIn(final String phrase) {
        final List<String> words = AllergenLexicon.words(phrase);
        final List<String> found = new ArrayList<>();
        final List<String> negated = new ArrayList<>();

        int position = 0;
        while (position < words.size()) {
            final int matchedLength = longestMatchAt(words, position);
            if (matchedLength == 0) {
                position = position + 1;
                continue;
            }
            final int end = position + matchedLength;
            final String key = String.join(" ", words.subList(position, end));
            final List<String> substances = AllergenLexicon.substancesOf(key);

            final boolean freeAfter = end < words.size() && NEGATE_AFTER.equals(words.get(end));
            final boolean negationBefore = position > 0 && NEGATE_BEFORE.contains(words.get(position - 1));
            if (freeAfter || negationBefore) {
                negated.addAll(substances);
            } else {
                found.addAll(substances);
            }
            position = end;
        }

        final Set<String> kept = new LinkedHashSet<>();
        for (final String substance : found) {
            boolean cancelled = false;
            for (final String negatedTerm : negated) {
                if (AllergenMatcher.foodDeclaresAllergen(List.of(negatedTerm), substance)) {
                    cancelled = true;
                    break;
                }
            }
            if (!cancelled) {
                kept.add(substance);
            }
        }
        return new ArrayList<>(kept);
    }

    /**
     * Finds the longest lexicon phrase that starts at a position.
     *
     * @param words
     *            the normalized words of one ingredient phrase
     * @param start
     *            the position to look at
     * @return how many words the longest match covers; 0 when no lexicon
     *         phrase starts here
     */
    private static int longestMatchAt(final List<String> words, final int start) {
        final int maxLength = Math.min(AllergenLexicon.longestPhraseWords(), words.size() - start);
        for (int length = maxLength; length >= 1; length = length - 1) {
            final String candidate = String.join(" ", words.subList(start, start + length));
            if (AllergenLexicon.substancesOf(candidate) != null) {
                return length;
            }
        }
        return 0;
    }
}
