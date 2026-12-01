package FoodSeer.audit;

import java.util.List;

/**
 * Staff workflow for the ingredient allergen auditor.
 */
public interface AllergenAuditService {

    /**
     * @return one row per dish on the menu, with its audit status
     */
    List<AuditDtos.DishSummary> menu();

    /**
     * @param foodId
     *            the inherited Food id
     * @return the dish's full audit
     */
    AuditDtos.DishAudit dish(Long foodId);

    /**
     * Saves a dish's ingredient list and audits it.
     *
     * @param foodId
     *            the inherited Food id
     * @param ingredients
     *            the ingredient list; must not be blank
     * @param username
     *            who saved it
     * @return the dish's audit after saving
     */
    AuditDtos.DishAudit saveIngredients(Long foodId, String ingredients, String username);

    /**
     * Audits one dish again with its saved ingredients and current tags.
     *
     * @param foodId
     *            the inherited Food id
     * @return the dish's audit
     */
    AuditDtos.DishAudit audit(Long foodId);

    /**
     * Audits every dish that has an ingredient list.
     *
     * @return what the run found
     */
    AuditDtos.MenuAuditResult auditMenu();

    /**
     * Accepts a finding: adds the missing tag to the dish.
     *
     * @param findingId
     *            the finding
     * @param username
     *            who accepted it
     * @return the dish's audit after the fix
     */
    AuditDtos.DishAudit applyFix(Long findingId, String username);

    /**
     * Dismisses a finding, with the reason staff gave.
     *
     * @param findingId
     *            the finding
     * @param reason
     *            why it does not apply; must not be blank
     * @param username
     *            who dismissed it
     * @return the dish's audit after dismissing
     */
    AuditDtos.DishAudit dismiss(Long findingId, String reason, String username);

    /**
     * @return totals for the summary tiles
     */
    AuditDtos.Summary summary();
}
