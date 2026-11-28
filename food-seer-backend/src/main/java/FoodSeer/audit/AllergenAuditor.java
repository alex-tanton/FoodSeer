package FoodSeer.audit;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import FoodSeer.service.AllergenMatcher;

/**
 * Compares what a dish's ingredients contain with the allergen tags on the
 * menu, and reports the gaps.
 *
 * A substance counts as declared when the inherited
 * {@link AllergenMatcher#foodDeclaresAllergen(Collection, String)} says one of
 * the dish's tags covers it. That is the same check trace-back uses, so a
 * dish the auditor passes is a dish trace-back can find, and the tags the
 * auditor suggests are tags every other feature already reads (rescue
 * matching, group dining, the meal planner).
 */
public final class AllergenAuditor {

    /** Utility class, not meant to be created. */
    private AllergenAuditor() {
        // prevent instantiation
    }

    /**
     * Audits one dish.
     *
     * @param ingredientsText
     *            the dish's ingredient list; may be null or blank
     * @param declaredTags
     *            the dish's current allergen tags, such as ["DAIRY", "GLUTEN"];
     *            may be null
     * @return the audit report; never null
     */
    public static AuditReport audit(final String ingredientsText, final Collection<String> declaredTags) {
        final List<String> tags = new ArrayList<>();
        if (declaredTags != null) {
            for (final String tag : declaredTags) {
                if (tag != null && !tag.trim().isEmpty()) {
                    tags.add(tag.trim());
                }
            }
        }

        final List<AllergenHit> hits = IngredientAllergenExtractor.extract(ingredientsText);

        // Missing tags, grouped by the tag that would fix them.
        final Map<String, Set<String>> missingSubstances = new LinkedHashMap<>();
        final Map<String, Set<String>> missingEvidence = new LinkedHashMap<>();
        final Set<String> precautionaryTags = new LinkedHashSet<>();

        for (final AllergenHit hit : hits) {
            final boolean declared = AllergenMatcher.foodDeclaresAllergen(tags, hit.substance());
            if (declared) {
                continue;
            }
            if (hit.precautionary()) {
                precautionaryTags.add(hit.tag());
                continue;
            }
            if (!missingSubstances.containsKey(hit.tag())) {
                missingSubstances.put(hit.tag(), new LinkedHashSet<>());
                missingEvidence.put(hit.tag(), new LinkedHashSet<>());
            }
            missingSubstances.get(hit.tag()).add(hit.substance());
            missingEvidence.get(hit.tag()).add(hit.evidence());
        }

        final List<MissingTag> missing = new ArrayList<>();
        for (final String tag : AllergenLexicon.tags()) {
            if (missingSubstances.containsKey(tag)) {
                missing.add(new MissingTag(tag, new ArrayList<>(missingSubstances.get(tag)),
                        new ArrayList<>(missingEvidence.get(tag))));
            }
        }

        // A tag the dish already declares as precautionary is not reported again.
        final List<String> precautionary = new ArrayList<>();
        for (final String tag : AllergenLexicon.tags()) {
            if (precautionaryTags.contains(tag) && !missingSubstances.containsKey(tag)) {
                precautionary.add(tag);
            }
        }

        // Declared tags no ingredient supports: shown to staff, never auto-removed.
        final List<String> unsupported = new ArrayList<>();
        for (final String tag : tags) {
            boolean supported = false;
            for (final AllergenHit hit : hits) {
                if (AllergenMatcher.foodDeclaresAllergen(List.of(tag), hit.substance())) {
                    supported = true;
                    break;
                }
            }
            if (!supported) {
                unsupported.add(tag);
            }
        }

        return new AuditReport(hits, missing, precautionary, unsupported);
    }

    /**
     * Builds the dish's tag list after accepting some suggested fixes.
     * Existing tags are kept as they are, in their order; each accepted tag
     * is appended once.
     *
     * @param declaredTags
     *            the dish's current tags; may be null
     * @param tagsToAdd
     *            the tags staff accepted, such as ["SESAME"]
     * @return the new tag list
     */
    public static List<String> withAddedTags(final Collection<String> declaredTags,
            final Collection<String> tagsToAdd) {
        final List<String> result = new ArrayList<>();
        final Set<String> present = new LinkedHashSet<>();
        if (declaredTags != null) {
            for (final String tag : declaredTags) {
                if (tag != null && !tag.trim().isEmpty()) {
                    result.add(tag);
                    present.add(AllergenMatcher.normalizeTerm(tag));
                }
            }
        }
        if (tagsToAdd != null) {
            for (final String tag : tagsToAdd) {
                if (tag == null || tag.trim().isEmpty()) {
                    continue;
                }
                final String normalized = AllergenMatcher.normalizeTerm(tag);
                if (present.add(normalized)) {
                    result.add(tag.trim());
                }
            }
        }
        return result;
    }
}
