package FoodSeer.audit;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Staff endpoints for the ingredient allergen auditor. Every endpoint is
 * limited to staff and admins.
 */
@CrossOrigin("*")
@RestController
@RequestMapping("/api/audit")
public class AllergenAuditController {

    private final AllergenAuditService service;

    public AllergenAuditController(final AllergenAuditService service) {
        this.service = service;
    }

    /** Every dish on the menu with its audit status. */
    @GetMapping("/dishes")
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public List<AuditDtos.DishSummary> menu() {
        return service.menu();
    }

    /** One dish's full audit. */
    @GetMapping("/dishes/{foodId}")
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public AuditDtos.DishAudit dish(@PathVariable("foodId") final Long foodId) {
        return service.dish(foodId);
    }

    /** Saves a dish's ingredient list and audits it. */
    @PutMapping("/dishes/{foodId}/ingredients")
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public AuditDtos.DishAudit saveIngredients(@PathVariable("foodId") final Long foodId,
            @RequestBody final AuditDtos.IngredientsRequest request, final Authentication authentication) {
        final String ingredients = request == null ? null : request.ingredients();
        return service.saveIngredients(foodId, ingredients, authentication.getName());
    }

    /** Audits one dish again. */
    @PostMapping("/dishes/{foodId}/audit")
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public AuditDtos.DishAudit audit(@PathVariable("foodId") final Long foodId) {
        return service.audit(foodId);
    }

    /** Audits every dish that has ingredients. */
    @PostMapping("/run")
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public AuditDtos.MenuAuditResult auditMenu() {
        return service.auditMenu();
    }

    /** Adds a finding's missing tag to the dish. */
    @PostMapping("/findings/{id}/fix")
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public AuditDtos.DishAudit applyFix(@PathVariable("id") final Long findingId,
            final Authentication authentication) {
        return service.applyFix(findingId, authentication.getName());
    }

    /** Dismisses a finding with a reason. */
    @PostMapping("/findings/{id}/dismiss")
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public AuditDtos.DishAudit dismiss(@PathVariable("id") final Long findingId,
            @RequestBody final AuditDtos.DismissRequest request, final Authentication authentication) {
        final String reason = request == null ? null : request.reason();
        return service.dismiss(findingId, reason, authentication.getName());
    }

    /** Totals for the summary tiles. */
    @GetMapping("/summary")
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public AuditDtos.Summary summary() {
        return service.summary();
    }

    /** Bad input, such as blank ingredients or a blank reason, is a 400. */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(final IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
    }

    /** Acting on a finding that is no longer open, or auditing without ingredients, is a 409. */
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> conflict(final IllegalStateException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
    }
}
