import React, { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react';
import {
  applyFix,
  auditDish,
  auditWholeMenu,
  dismissFinding,
  getAuditMenu,
  getAuditSummary,
  getDishAudit,
  saveIngredients,
} from '../../services/allergenAuditApi';
import '../SurplusMarketplace.css';
import './AllergenAudit.css';

const STATUS_LABELS = {
  NEEDS_REVIEW: 'Needs review',
  CLEAN: 'Clean',
  NO_INGREDIENTS: 'No ingredients yet',
};

const FINDING_LABELS = {
  OPEN: 'Open',
  FIXED: 'Fixed',
  DISMISSED: 'Dismissed',
  CLEARED: 'Cleared',
};

// Space left between the sticky navigation bar and the opened dish panel, in pixels.
const PANEL_SCROLL_GAP = 16;

const statusClass = (status) =>
  `audit-status audit-status-${status.toLowerCase().replace(/_/g, '-')}`;

const listOrNone = (items) => (items.length === 0 ? 'none' : items.join(', '));

const Totals = ({ summary }) => (
  <div className="audit-numbers" aria-label="Audit totals">
    <div>
      <strong>{summary.withIngredients}</strong>dishes with ingredients
    </div>
    <div>
      <strong>{summary.needsReview}</strong>need review
    </div>
    <div>
      <strong>{summary.clean}</strong>clean
    </div>
    <div>
      <strong>{summary.openFindings}</strong>open findings
    </div>
    <div>
      <strong>{summary.fixed}</strong>tags added
    </div>
    <div>
      <strong>{summary.dismissed}</strong>dismissed
    </div>
  </div>
);

const MenuTable = ({ dishes, selectedId, onOpen }) => (
  <table className="audit-table" aria-label="Menu audit">
    <thead>
      <tr>
        <th>Dish</th>
        <th>Tags</th>
        <th>Status</th>
        <th>Missing</th>
        <th></th>
      </tr>
    </thead>
    <tbody>
      {dishes.map((dish) => (
        <tr key={dish.foodId} className={dish.foodId === selectedId ? 'audit-selected' : ''}>
          <td>{dish.foodName}</td>
          <td>{listOrNone(dish.tags)}</td>
          <td>
            <span className={statusClass(dish.status)}>{STATUS_LABELS[dish.status]}</span>
          </td>
          <td>{dish.missingTags.join(', ')}</td>
          <td>
            <button onClick={() => onOpen(dish.foodId)}>Open {dish.foodName}</button>
          </td>
        </tr>
      ))}
    </tbody>
  </table>
);

const OpenFinding = ({ finding, busy, onFix, onDismiss }) => {
  const [dismissing, setDismissing] = useState(false);
  const [reason, setReason] = useState('');

  return (
    <li className="audit-finding">
      <p>
        <strong>Missing {finding.tag}</strong> · found in: {finding.evidence.join(', ')}
      </p>
      <div className="header-actions">
        <button disabled={busy} onClick={() => onFix(finding.id)}>
          Add {finding.tag} tag
        </button>
        {!dismissing && (
          <button disabled={busy} onClick={() => setDismissing(true)}>
            Dismiss {finding.tag}
          </button>
        )}
      </div>
      {dismissing && (
        <div className="audit-dismiss">
          <label htmlFor={`reason-${finding.id}`}>Why does {finding.tag} not apply?</label>
          <input
            id={`reason-${finding.id}`}
            value={reason}
            onChange={(event) => setReason(event.target.value)}
            placeholder="For example: we use tamari, which is wheat free"
          />
          <button
            disabled={busy || reason.trim() === ''}
            onClick={() => onDismiss(finding.id, reason)}
          >
            Confirm dismiss
          </button>
          <button
            disabled={busy}
            onClick={() => {
              setDismissing(false);
              setReason('');
            }}
          >
            Cancel
          </button>
        </div>
      )}
    </li>
  );
};

const DishPanel = ({ dish, busy, onSave, onAudit, onFix, onDismiss }) => {
  const [draft, setDraft] = useState(dish.ingredients || '');
  const panelRef = useRef(null);

  useEffect(() => {
    setDraft(dish.ingredients || '');
  }, [dish.foodId, dish.ingredients]);

  // The menu table sits below the panel, so scroll the panel into view whenever
  // a different dish is opened. The navigation bar is sticky, so stop just below
  // it instead of letting it cover the top of the panel.
  // useLayoutEffect runs right after the panel is drawn, so the scroll
  // happens in the same step instead of a moment later.
  useLayoutEffect(() => {
    const panel = panelRef.current;
    if (!panel) {
      return;
    }
    const navigation = document.querySelector('.main-navigation');
    const navigationHeight = navigation ? navigation.getBoundingClientRect().height : 0;
    const panelTop = panel.getBoundingClientRect().top + window.scrollY;
    const target = Math.max(0, panelTop - navigationHeight - PANEL_SCROLL_GAP);
    window.scrollTo({ top: target, behavior: 'smooth' });
  }, [dish.foodId]);

  return (
    <article ref={panelRef} className="surplus-panel" aria-label={`Audit of ${dish.foodName}`}>
      <h3>
        {dish.foodName}{' '}
        <span className={statusClass(dish.status)}>{STATUS_LABELS[dish.status]}</span>
      </h3>
      <p>Current tags: {listOrNone(dish.tags)}</p>

      <label htmlFor="ingredients">Ingredients</label>
      <textarea
        id="ingredients"
        rows={4}
        value={draft}
        onChange={(event) => setDraft(event.target.value)}
        placeholder="For example: chickpeas, tahini, lemon juice, pita bread. May contain sesame."
      />
      <div className="header-actions">
        <button disabled={busy || draft.trim() === ''} onClick={() => onSave(dish.foodId, draft)}>
          Save and audit
        </button>
        {dish.ingredients && (
          <button disabled={busy} onClick={() => onAudit(dish.foodId)}>
            Audit again
          </button>
        )}
      </div>
      {dish.ingredientsUpdatedBy && (
        <p className="audit-muted">
          Last saved by {dish.ingredientsUpdatedBy} on{' '}
          {new Date(dish.ingredientsUpdatedAt).toLocaleString()}
        </p>
      )}

      {dish.openFindings.length > 0 && (
        <>
          <h4>Open findings ({dish.openFindings.length})</h4>
          <ul className="audit-list">
            {dish.openFindings.map((finding) => (
              <OpenFinding
                key={finding.id}
                finding={finding}
                busy={busy}
                onFix={onFix}
                onDismiss={onDismiss}
              />
            ))}
          </ul>
        </>
      )}

      {dish.precautionary.length > 0 && (
        <p className="audit-advisory">
          May contain (advisory, not added automatically): {dish.precautionary.join(', ')}
        </p>
      )}
      {dish.unsupported.length > 0 && (
        <p className="audit-muted">
          Tags with no ingredient behind them: {dish.unsupported.join(', ')}
        </p>
      )}

      {dish.hits.length > 0 && (
        <>
          <h4>What the auditor found</h4>
          <table className="audit-table" aria-label="Allergens found">
            <tbody>
              {dish.hits.map((hit) => (
                <tr key={`${hit.substance}-${hit.evidence}-${hit.precautionary}`}>
                  <td>{hit.substance}</td>
                  <td>{hit.tag}</td>
                  <td>
                    {hit.precautionary ? 'may contain' : 'contains'}: {hit.evidence}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </>
      )}

      {dish.history.length > 0 && (
        <>
          <h4>History</h4>
          <ul className="audit-list" aria-label="Finding history">
            {dish.history.map((finding) => (
              <li key={finding.id}>
                {finding.tag}: {FINDING_LABELS[finding.status]}
                {finding.resolvedBy ? ` by ${finding.resolvedBy}` : ''}
                {finding.note ? ` (${finding.note})` : ''}
              </li>
            ))}
          </ul>
        </>
      )}
    </article>
  );
};

// Staff page: enter each dish's ingredients, see which allergens its tags leave
// out, and add the missing tag or dismiss the finding with a reason.
const AllergenAudit = () => {
  const [dishes, setDishes] = useState([]);
  const [summary, setSummary] = useState(null);
  const [selected, setSelected] = useState(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');

  const loadMenu = useCallback(async () => {
    const [menu, totals] = await Promise.all([getAuditMenu(), getAuditSummary()]);
    setDishes(menu);
    setSummary(totals);
  }, []);

  useEffect(() => {
    const start = async () => {
      try {
        await loadMenu();
      } catch (loadError) {
        setError(loadError.message);
      } finally {
        setLoading(false);
      }
    };
    start();
  }, [loadMenu]);

  const run = async (action) => {
    setBusy(true);
    setError('');
    setMessage('');
    try {
      await action();
    } catch (actionError) {
      setError(actionError.message);
    } finally {
      setBusy(false);
    }
  };

  const openDish = (foodId) =>
    run(async () => {
      setSelected(await getDishAudit(foodId));
    });

  const afterChange = async (dish, text) => {
    setSelected(dish);
    setMessage(text);
    await loadMenu();
  };

  const save = (foodId, ingredients) =>
    run(async () => {
      const dish = await saveIngredients(foodId, ingredients);
      const found = dish.openFindings.length;
      await afterChange(
        dish,
        found === 0
          ? `Saved. Every allergen in ${dish.foodName} is tagged.`
          : `Saved. ${dish.foodName} is missing ${found} tag${found === 1 ? '' : 's'}.`
      );
    });

  const auditAgain = (foodId) =>
    run(async () => {
      const dish = await auditDish(foodId);
      await afterChange(dish, `Audited ${dish.foodName} again.`);
    });

  const fix = (findingId) =>
    run(async () => {
      const dish = await applyFix(findingId);
      await afterChange(
        dish,
        `Tag added. ${dish.foodName} now declares: ${listOrNone(dish.tags)}.`
      );
    });

  const dismiss = (findingId, reason) =>
    run(async () => {
      const dish = await dismissFinding(findingId, reason);
      await afterChange(dish, 'Finding dismissed. The reason is kept in the history.');
    });

  const auditMenu = () =>
    run(async () => {
      const result = await auditWholeMenu();
      setMessage(
        `Audited ${result.dishesAudited} dishes: ${result.dishesNeedingReview} need review, ` +
          `${result.openFindings} open findings, ${result.newFindings} new.`
      );
      await loadMenu();
      if (selected) {
        setSelected(await getDishAudit(selected.foodId));
      }
    });

  if (loading) {
    return (
      <div className="surplus-marketplace">
        <p>Loading the allergen audit...</p>
      </div>
    );
  }

  return (
    <div className="surplus-marketplace">
      <div className="surplus-heading">
        <h1>🔎 Allergen audit</h1>
        <button disabled={busy} onClick={auditMenu}>
          Audit whole menu
        </button>
      </div>
      <p>
        Enter a dish&apos;s ingredients and the auditor checks them against the dish&apos;s allergen
        tags. A missing tag is a dish that allergy filters, trace-back, rescue matching, group
        dining and the meal planner would treat as safe when it is not.
      </p>
      {message && <p className="audit-message">{message}</p>}
      {error && <p className="audit-error">{error}</p>}
      {summary && <Totals summary={summary} />}
      {selected && (
        <DishPanel
          dish={selected}
          busy={busy}
          onSave={save}
          onAudit={auditAgain}
          onFix={fix}
          onDismiss={dismiss}
        />
      )}
      {dishes.length === 0 ? (
        <p>No dishes on the menu yet.</p>
      ) : (
        <MenuTable
          dishes={dishes}
          selectedId={selected ? selected.foodId : null}
          onOpen={openDish}
        />
      )}
    </div>
  );
};

export default AllergenAudit;
