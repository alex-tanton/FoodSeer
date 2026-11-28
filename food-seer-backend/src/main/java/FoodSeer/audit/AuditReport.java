package FoodSeer.audit;

import java.util.ArrayList;
import java.util.List;

/**
 * Result of auditing one dish.
 *
 * @param hits
 *            every allergen found in the ingredient list, with its phrase
 * @param missing
 *            allergens the ingredients contain but the tags do not declare,
 *            one entry per tag that would fix them, in the app's tag order
 * @param precautionary
 *            tags only suggested by a "may contain" statement and not yet
 *            declared; advisory, never applied automatically
 * @param unsupported
 *            declared tags no ingredient supports; advisory, never removed
 *            automatically, because declaring too much is safe
 */
public record AuditReport(List<AllergenHit> hits, List<MissingTag> missing, List<String> precautionary,
        List<String> unsupported) {

    /**
     * @return true when every allergen in the ingredients is declared
     */
    public boolean clean() {
        return missing.isEmpty();
    }

    /**
     * @return the tags that would fix every missing allergen, in order
     */
    public List<String> suggestedTags() {
        final List<String> tags = new ArrayList<>();
        for (final MissingTag gap : missing) {
            tags.add(gap.tag());
        }
        return tags;
    }
}
