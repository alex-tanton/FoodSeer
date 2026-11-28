package FoodSeer.audit;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Request and response bodies for the allergen audit endpoints.
 */
public final class AuditDtos {

    /** Dish has no ingredient list yet, so it cannot be audited. */
    public static final String NO_INGREDIENTS = "NO_INGREDIENTS";

    /** Every allergen in the ingredients is declared. */
    public static final String CLEAN = "CLEAN";

    /** At least one finding is open. */
    public static final String NEEDS_REVIEW = "NEEDS_REVIEW";

    private AuditDtos() {
        // holder for nested records
    }

    /** Body of PUT /api/audit/dishes/{foodId}/ingredients. */
    public record IngredientsRequest(String ingredients) {
    }

    /** Body of POST /api/audit/findings/{id}/dismiss. */
    public record DismissRequest(String reason) {
    }

    /** One finding as the staff page shows it. */
    public record Finding(Long id, Long foodId, String tag, List<String> substances, List<String> evidence,
            FindingStatus status, Instant createdAt, Instant resolvedAt, String resolvedBy, String note) {

        /**
         * @param finding
         *            the stored finding
         * @return the response body for it
         */
        static Finding of(final AuditFinding finding) {
            return new Finding(finding.getId(), finding.getFoodId(), finding.getTag(),
                    split(finding.getSubstances(), ","), split(finding.getEvidence(), " | "), finding.getStatus(),
                    finding.getCreatedAt(), finding.getResolvedAt(), finding.getResolvedBy(), finding.getNote());
        }
    }

    /** One row of the menu table. */
    public record DishSummary(Long foodId, String foodName, List<String> tags, boolean hasIngredients,
            String status, int openFindings, List<String> missingTags) {
    }

    /** Everything about one dish's audit. */
    public record DishAudit(Long foodId, String foodName, List<String> tags, String ingredients,
            Instant ingredientsUpdatedAt, String ingredientsUpdatedBy, String status, List<AllergenHit> hits,
            List<Finding> openFindings, List<String> precautionary, List<String> unsupported,
            List<Finding> history) {
    }

    /** What auditing the whole menu did. */
    public record MenuAuditResult(int dishesAudited, int dishesNeedingReview, int openFindings, int newFindings) {
    }

    /** Totals for the summary tiles. */
    public record Summary(int dishes, int withIngredients, int clean, int needsReview, long openFindings,
            long fixed, long dismissed) {
    }

    /**
     * Splits a stored list back into items.
     *
     * @param joined
     *            the stored text, may be null
     * @param separator
     *            the separator used when storing
     * @return the items, without blanks
     */
    static List<String> split(final String joined, final String separator) {
        final List<String> items = new ArrayList<>();
        if (joined == null || joined.isEmpty()) {
            return items;
        }
        int start = 0;
        while (start <= joined.length()) {
            final int next = joined.indexOf(separator, start);
            final int end = next < 0 ? joined.length() : next;
            final String item = joined.substring(start, end).trim();
            if (!item.isEmpty()) {
                items.add(item);
            }
            if (next < 0) {
                break;
            }
            start = next + separator.length();
        }
        return items;
    }
}
