package FoodSeer.audit;

import java.util.List;

/**
 * One allergen tag a dish should carry but does not.
 *
 * @param tag
 *            the tag that would fix it, such as "SESAME"
 * @param substances
 *            the substances behind it, such as ["SESAME"] or ["CASHEW", "ALMOND"]
 * @param evidence
 *            the ingredient phrases they were found in, such as ["tahini"]
 */
public record MissingTag(String tag, List<String> substances, List<String> evidence) {
}
