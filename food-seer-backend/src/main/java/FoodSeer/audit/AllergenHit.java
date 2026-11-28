package FoodSeer.audit;

/**
 * One allergen found in a dish's ingredient list.
 *
 * @param substance
 *            the specific substance, such as "CASHEW" or "MILK"; always one the
 *            inherited AllergenMatcher understands
 * @param tag
 *            the menu tag that declares it, such as "TREE-NUTS"
 * @param evidence
 *            the ingredient phrase it was found in, as the staff member typed
 *            it, such as "cashew cream"
 * @param precautionary
 *            true when the phrase came from a "may contain" or shared
 *            equipment statement rather than the ingredients themselves
 */
public record AllergenHit(String substance, String tag, String evidence, boolean precautionary) {
}
