package FoodSeer.audit;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import FoodSeer.entity.Food;
import FoodSeer.entity.SurplusOffer;
import FoodSeer.exception.ResourceNotFoundException;
import FoodSeer.repositories.FoodRepository;
import FoodSeer.repositories.SurplusOfferRepository;

/**
 * Stores ingredient lists, keeps the findings table in step with each audit,
 * and applies or dismisses findings.
 *
 * Tags are changed through the inherited {@link FoodRepository} on the
 * existing Food row. The inherited FoodService.updateFood rebuilds the Food
 * from a DTO that has no rating fields, which resets a dish's rating to 0, so
 * it is not used here.
 *
 * Surplus offers keep their own copy of the dish's tags (SurplusService copies
 * them when an offer is published, and reservations and rescue matching read
 * that copy), so an accepted fix is also added to the dish's live offers.
 */
@Service
@Transactional
public class AllergenAuditServiceImpl implements AllergenAuditService {

    /** Longest ingredient list accepted, matching the column size. */
    static final int MAX_INGREDIENTS_LENGTH = 2000;

    /** Longest dismissal reason accepted, matching the column size. */
    static final int MAX_REASON_LENGTH = 500;

    /** Name recorded when the auditor itself closes a finding. */
    static final String AUDITOR = "auditor";

    /** Longest stored evidence text, matching the column size. */
    static final int MAX_EVIDENCE_LENGTH = 1000;

    /** Longest stored substances text, matching the column size. */
    static final int MAX_SUBSTANCES_LENGTH = 500;

    /** Separator between evidence phrases in the stored text. */
    static final String EVIDENCE_SEPARATOR = " | ";

    private final FoodRepository foods;
    private final DishIngredientsRepository ingredients;
    private final AuditFindingRepository findings;
    private final SurplusOfferRepository surplusOffers;
    private final Clock clock;

    @Autowired
    public AllergenAuditServiceImpl(final FoodRepository foods, final DishIngredientsRepository ingredients,
            final AuditFindingRepository findings, final SurplusOfferRepository surplusOffers) {
        this(foods, ingredients, findings, surplusOffers, Clock.systemUTC());
    }

    AllergenAuditServiceImpl(final FoodRepository foods, final DishIngredientsRepository ingredients,
            final AuditFindingRepository findings, final SurplusOfferRepository surplusOffers,
            final Clock clock) {
        this.foods = foods;
        this.ingredients = ingredients;
        this.findings = findings;
        this.surplusOffers = surplusOffers;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AuditDtos.DishSummary> menu() {
        final List<AuditDtos.DishSummary> rows = new ArrayList<>();
        for (final Food food : foods.findAll()) {
            final Optional<DishIngredients> saved = ingredients.findByFoodId(food.getId());
            final List<String> missingTags = new ArrayList<>();
            for (final AuditFinding finding : findings.findByFoodIdOrderByCreatedAtAscIdAsc(food.getId())) {
                if (finding.getStatus() == FindingStatus.OPEN) {
                    missingTags.add(finding.getTag());
                }
            }
            final String status = statusOf(saved.isPresent(), missingTags.size());
            rows.add(new AuditDtos.DishSummary(food.getId(), food.getFoodName(), tagsOf(food), saved.isPresent(),
                    status, missingTags.size(), missingTags));
        }
        return rows;
    }

    @Override
    @Transactional(readOnly = true)
    public AuditDtos.DishAudit dish(final Long foodId) {
        return view(requireFood(foodId));
    }

    @Override
    public AuditDtos.DishAudit saveIngredients(final Long foodId, final String text, final String username) {
        final Food food = requireFood(foodId);
        if (text == null || text.trim().isEmpty()) {
            throw new IllegalArgumentException("Enter the dish's ingredients.");
        }
        final String trimmed = text.trim();
        if (trimmed.length() > MAX_INGREDIENTS_LENGTH) {
            throw new IllegalArgumentException(
                    "Ingredient lists can be at most " + MAX_INGREDIENTS_LENGTH + " characters.");
        }
        final DishIngredients record = ingredients.findByFoodId(foodId).orElseGet(DishIngredients::new);
        record.setFoodId(foodId);
        record.setIngredientsText(trimmed);
        record.setUpdatedAt(clock.instant());
        record.setUpdatedBy(username);
        ingredients.save(record);

        sync(food, trimmed);
        return view(food);
    }

    @Override
    public AuditDtos.DishAudit audit(final Long foodId) {
        final Food food = requireFood(foodId);
        final DishIngredients saved = ingredients.findByFoodId(foodId).orElseThrow(
                () -> new IllegalStateException("Add the dish's ingredients before auditing it."));
        sync(food, saved.getIngredientsText());
        return view(food);
    }

    @Override
    public AuditDtos.MenuAuditResult auditMenu() {
        int audited = 0;
        int needingReview = 0;
        int open = 0;
        int created = 0;
        for (final DishIngredients saved : ingredients.findAll()) {
            final Optional<Food> food = foods.findById(saved.getFoodId());
            if (food.isEmpty()) {
                continue;
            }
            final SyncResult result = sync(food.get(), saved.getIngredientsText());
            audited = audited + 1;
            created = created + result.created();
            open = open + result.open();
            if (result.open() > 0) {
                needingReview = needingReview + 1;
            }
        }
        return new AuditDtos.MenuAuditResult(audited, needingReview, open, created);
    }

    @Override
    public AuditDtos.DishAudit applyFix(final Long findingId, final String username) {
        final AuditFinding finding = requireOpenFinding(findingId);
        final Food food = requireFood(finding.getFoodId());

        final List<String> tagsToAdd = AllergenLexicon.tagsToApply(finding.getTag());
        final List<String> updated = AllergenAuditor.withAddedTags(tagsOf(food), tagsToAdd);
        food.setAllergies(new ArrayList<>(updated));
        foods.save(food);
        final int offersUpdated = addTagsToLiveSurplusOffers(food.getId(), tagsToAdd);

        finding.setStatus(FindingStatus.FIXED);
        finding.setResolvedAt(clock.instant());
        finding.setResolvedBy(username);
        finding.setNote(fixNote(tagsToAdd, offersUpdated));
        findings.save(finding);

        final Optional<DishIngredients> saved = ingredients.findByFoodId(food.getId());
        if (saved.isPresent()) {
            sync(food, saved.get().getIngredientsText());
        }
        return view(food);
    }

    @Override
    public AuditDtos.DishAudit dismiss(final Long findingId, final String reason, final String username) {
        if (reason == null || reason.trim().isEmpty()) {
            throw new IllegalArgumentException("Give a reason for dismissing this finding.");
        }
        final String trimmed = reason.trim();
        if (trimmed.length() > MAX_REASON_LENGTH) {
            throw new IllegalArgumentException("Reasons can be at most " + MAX_REASON_LENGTH + " characters.");
        }
        final AuditFinding finding = requireOpenFinding(findingId);
        finding.setStatus(FindingStatus.DISMISSED);
        finding.setResolvedAt(clock.instant());
        finding.setResolvedBy(username);
        finding.setNote(trimmed);
        findings.save(finding);
        return view(requireFood(finding.getFoodId()));
    }

    @Override
    @Transactional(readOnly = true)
    public AuditDtos.Summary summary() {
        int dishes = 0;
        int withIngredients = 0;
        int clean = 0;
        int needsReview = 0;
        for (final AuditDtos.DishSummary row : menu()) {
            dishes = dishes + 1;
            if (row.hasIngredients()) {
                withIngredients = withIngredients + 1;
            }
            if (AuditDtos.CLEAN.equals(row.status())) {
                clean = clean + 1;
            }
            if (AuditDtos.NEEDS_REVIEW.equals(row.status())) {
                needsReview = needsReview + 1;
            }
        }
        return new AuditDtos.Summary(dishes, withIngredients, clean, needsReview,
                findings.countByStatus(FindingStatus.OPEN), findings.countByStatus(FindingStatus.FIXED),
                findings.countByStatus(FindingStatus.DISMISSED));
    }

    /**
     * Adds tags to every surplus offer for a dish that can still be reserved:
     * not expired and with portions left. Closed offers are history and stay as
     * they were.
     *
     * @param foodId
     *            the dish
     * @param tagsToAdd
     *            the tags staff accepted
     * @return how many offers changed
     */
    int addTagsToLiveSurplusOffers(final Long foodId, final List<String> tagsToAdd) {
        int changed = 0;
        final List<SurplusOffer> live = surplusOffers
                .findByExpiresAtAfterAndRemainingPortionsGreaterThanOrderByExpiresAtAsc(clock.instant(), 0);
        for (final SurplusOffer offer : live) {
            if (!foodId.equals(offer.getFoodId())) {
                continue;
            }
            final List<String> before = offer.getAllergens() == null ? new ArrayList<>() : offer.getAllergens();
            final List<String> after = AllergenAuditor.withAddedTags(before, tagsToAdd);
            if (after.size() != before.size()) {
                offer.setAllergens(new ArrayList<>(after));
                surplusOffers.save(offer);
                changed = changed + 1;
            }
        }
        return changed;
    }

    /**
     * @return the note stored on a fixed finding, such as "Added MILK, DAIRY.
     *         Updated 1 live surplus offer."
     */
    static String fixNote(final List<String> tagsAdded, final int offersUpdated) {
        final StringBuilder note = new StringBuilder("Added ").append(String.join(", ", tagsAdded)).append('.');
        if (offersUpdated == 1) {
            note.append(" Updated 1 live surplus offer.");
        } else if (offersUpdated > 1) {
            note.append(" Updated ").append(offersUpdated).append(" live surplus offers.");
        }
        return note.toString();
    }

    /**
     * Joins items for a size-limited column. Items that do not fit are left out
     * and counted at the end ("+3 more"), and a single item longer than the
     * limit is shortened, so the text never exceeds the column.
     *
     * @param items
     *            the items, in order
     * @param separator
     *            placed between items
     * @param maxLength
     *            the column size
     * @return the joined text, at most maxLength characters
     */
    static String joinWithin(final List<String> items, final String separator, final int maxLength) {
        if (items.isEmpty()) {
            return "";
        }
        // the longest ending we could need, kept free until the last item
        final String longestEnding = separator + "+" + items.size() + " more";
        final StringBuilder joined = new StringBuilder();
        int kept = 0;
        for (final String item : items) {
            final String piece = kept == 0 ? item : separator + item;
            final boolean isLastItem = kept == items.size() - 1;
            final int room = isLastItem ? maxLength : maxLength - longestEnding.length();
            if (joined.length() + piece.length() > room) {
                break;
            }
            joined.append(piece);
            kept = kept + 1;
        }
        if (kept == 0) {
            // the first item alone is too long, so keep a shortened copy of it
            final String shortened = "...";
            final int endingRoom = items.size() > 1 ? longestEnding.length() : 0;
            final int room = maxLength - endingRoom - shortened.length();
            joined.append(items.get(0), 0, room).append(shortened);
            kept = 1;
        }
        final int left = items.size() - kept;
        if (left > 0) {
            joined.append(separator).append('+').append(left).append(" more");
        }
        return joined.toString();
    }

    /** How many findings a sync created, and how many are open after it. */
    record SyncResult(int created, int open) {
    }

    /**
     * Audits a dish and brings its findings in line with the result.
     * <ul>
     * <li>A missing tag with an open finding keeps that finding, with the
     * latest substances and evidence.</li>
     * <li>A missing tag with no open finding gets a new one, unless staff
     * already dismissed the same tag for the same evidence.</li>
     * <li>An open finding whose tag is no longer missing is cleared.</li>
     * </ul>
     *
     * @param food
     *            the dish
     * @param ingredientsText
     *            its saved ingredient list
     * @return how many findings were created and how many are open
     */
    SyncResult sync(final Food food, final String ingredientsText) {
        final AuditReport report = AllergenAuditor.audit(ingredientsText, tagsOf(food));
        final Map<String, MissingTag> missingByTag = new HashMap<>();
        for (final MissingTag gap : report.missing()) {
            missingByTag.put(gap.tag(), gap);
        }

        final List<AuditFinding> existing = findings.findByFoodIdOrderByCreatedAtAscIdAsc(food.getId());
        final Set<String> stillOpen = new HashSet<>();
        final Instant now = clock.instant();

        for (final AuditFinding finding : existing) {
            if (finding.getStatus() != FindingStatus.OPEN) {
                continue;
            }
            final MissingTag gap = missingByTag.get(finding.getTag());
            if (gap == null) {
                finding.setStatus(FindingStatus.CLEARED);
                finding.setResolvedAt(now);
                finding.setResolvedBy(AUDITOR);
                finding.setNote("No longer missing when the dish was audited again.");
            } else {
                finding.setSubstances(joinWithin(gap.substances(), ",", MAX_SUBSTANCES_LENGTH));
                finding.setEvidence(joinWithin(gap.evidence(), EVIDENCE_SEPARATOR, MAX_EVIDENCE_LENGTH));
                stillOpen.add(gap.tag());
            }
            findings.save(finding);
        }

        int created = 0;
        for (final MissingTag gap : report.missing()) {
            if (stillOpen.contains(gap.tag())) {
                continue;
            }
            final String evidence = joinWithin(gap.evidence(), EVIDENCE_SEPARATOR, MAX_EVIDENCE_LENGTH);
            if (wasDismissed(existing, gap.tag(), evidence)) {
                continue;
            }
            final AuditFinding finding = new AuditFinding();
            finding.setFoodId(food.getId());
            finding.setTag(gap.tag());
            finding.setSubstances(joinWithin(gap.substances(), ",", MAX_SUBSTANCES_LENGTH));
            finding.setEvidence(evidence);
            finding.setStatus(FindingStatus.OPEN);
            finding.setCreatedAt(now);
            findings.save(finding);
            stillOpen.add(gap.tag());
            created = created + 1;
        }
        return new SyncResult(created, stillOpen.size());
    }

    /**
     * @return true when staff already dismissed this tag for exactly this
     *         evidence, so the same finding should not come back
     */
    private static boolean wasDismissed(final List<AuditFinding> existing, final String tag, final String evidence) {
        for (final AuditFinding finding : existing) {
            final boolean sameGap = tag.equals(finding.getTag()) && evidence.equals(finding.getEvidence());
            if (sameGap && finding.getStatus() == FindingStatus.DISMISSED) {
                return true;
            }
        }
        return false;
    }

    /**
     * Builds the full audit view of a dish from its saved ingredients, its
     * current tags and its stored findings. Changes nothing.
     */
    private AuditDtos.DishAudit view(final Food food) {
        final Optional<DishIngredients> saved = ingredients.findByFoodId(food.getId());
        final List<AuditDtos.Finding> open = new ArrayList<>();
        final List<AuditDtos.Finding> history = new ArrayList<>();
        for (final AuditFinding finding : findings.findByFoodIdOrderByCreatedAtAscIdAsc(food.getId())) {
            if (finding.getStatus() == FindingStatus.OPEN) {
                open.add(AuditDtos.Finding.of(finding));
            } else {
                history.add(AuditDtos.Finding.of(finding));
            }
        }

        if (saved.isEmpty()) {
            return new AuditDtos.DishAudit(food.getId(), food.getFoodName(), tagsOf(food), null, null, null,
                    AuditDtos.NO_INGREDIENTS, List.of(), open, List.of(), List.of(), history);
        }
        final AuditReport report = AllergenAuditor.audit(saved.get().getIngredientsText(), tagsOf(food));
        return new AuditDtos.DishAudit(food.getId(), food.getFoodName(), tagsOf(food),
                saved.get().getIngredientsText(), saved.get().getUpdatedAt(), saved.get().getUpdatedBy(),
                statusOf(true, open.size()), report.hits(), open, report.precautionary(), report.unsupported(),
                history);
    }

    private static String statusOf(final boolean hasIngredients, final int openFindings) {
        if (!hasIngredients) {
            return AuditDtos.NO_INGREDIENTS;
        }
        if (openFindings > 0) {
            return AuditDtos.NEEDS_REVIEW;
        }
        return AuditDtos.CLEAN;
    }

    private static List<String> tagsOf(final Food food) {
        final List<String> tags = new ArrayList<>();
        if (food.getAllergies() != null) {
            for (final String tag : food.getAllergies()) {
                if (tag != null) {
                    tags.add(tag);
                }
            }
        }
        return tags;
    }

    private Food requireFood(final Long foodId) {
        return foods.findById(foodId)
                .orElseThrow(() -> new ResourceNotFoundException("Food does not exist with id " + foodId));
    }

    private AuditFinding requireOpenFinding(final Long findingId) {
        final AuditFinding finding = findings.findById(findingId)
                .orElseThrow(() -> new ResourceNotFoundException("Finding does not exist with id " + findingId));
        if (finding.getStatus() != FindingStatus.OPEN) {
            throw new IllegalStateException("This finding is already " + finding.getStatus().name().toLowerCase()
                    + ".");
        }
        return finding;
    }
}
