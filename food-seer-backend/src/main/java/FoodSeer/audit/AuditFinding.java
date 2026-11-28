package FoodSeer.audit;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * One allergen tag a dish was found to be missing, and what staff did about
 * it. Findings are never deleted, so the table is the audit history.
 */
@Entity
@Table(name = "allergen_audit_findings")
@Getter
@Setter
@NoArgsConstructor
public class AuditFinding {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The inherited Food id. */
    @Column(nullable = false)
    private Long foodId;

    /** The tag that would fix the gap, such as "SESAME". */
    @Column(nullable = false)
    private String tag;

    /** Substances behind the gap, comma separated, such as "CASHEW,PECAN". */
    @Column(nullable = false, length = 500)
    private String substances;

    /** Ingredient phrases that gave it away, separated by " | ". */
    @Column(nullable = false, length = 1000)
    private String evidence;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FindingStatus status;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant resolvedAt;

    private String resolvedBy;

    /** The dismissal reason, or a note from the auditor. */
    @Column(length = 500)
    private String note;
}
