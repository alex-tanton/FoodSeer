package FoodSeer.audit;

/**
 * Where an allergen audit finding stands.
 */
public enum FindingStatus {
    /** The dish's ingredients contain an allergen its tags do not declare. */
    OPEN,
    /** Staff accepted the fix and the missing tag was added to the dish. */
    FIXED,
    /** Staff decided the finding does not apply and gave a reason. */
    DISMISSED,
    /** A later audit no longer finds the gap, for example after the ingredients or tags changed. */
    CLEARED
}
