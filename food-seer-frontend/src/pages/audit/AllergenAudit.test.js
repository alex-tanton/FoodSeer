import React from 'react';
import { render, screen, waitFor, within } from '@testing-library/react';
import '@testing-library/jest-dom';
import userEvent from '@testing-library/user-event';
import AllergenAudit from './AllergenAudit';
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

jest.mock('../../services/allergenAuditApi', () => ({
  applyFix: jest.fn(),
  auditDish: jest.fn(),
  auditWholeMenu: jest.fn(),
  dismissFinding: jest.fn(),
  getAuditMenu: jest.fn(),
  getAuditSummary: jest.fn(),
  getDishAudit: jest.fn(),
  saveIngredients: jest.fn(),
}));

const summary = (overrides = {}) => ({
  dishes: 30,
  withIngredients: 2,
  clean: 1,
  needsReview: 1,
  openFindings: 1,
  fixed: 0,
  dismissed: 0,
  ...overrides,
});

const menu = [
  {
    foodId: 3,
    foodName: 'HUMMUS WRAP',
    tags: ['GLUTEN'],
    hasIngredients: true,
    status: 'NEEDS_REVIEW',
    openFindings: 1,
    missingTags: ['SESAME'],
  },
  {
    foodId: 4,
    foodName: 'GARDEN SALAD',
    tags: [],
    hasIngredients: false,
    status: 'NO_INGREDIENTS',
    openFindings: 0,
    missingTags: [],
  },
];

const finding = {
  id: 7,
  foodId: 3,
  tag: 'SESAME',
  substances: ['SESAME'],
  evidence: ['tahini'],
  status: 'OPEN',
  createdAt: '2026-11-28T18:00:00Z',
  resolvedAt: null,
  resolvedBy: null,
  note: null,
};

const hummus = (overrides = {}) => ({
  foodId: 3,
  foodName: 'HUMMUS WRAP',
  tags: ['GLUTEN'],
  ingredients: 'chickpeas, tahini, pita. May contain peanuts.',
  ingredientsUpdatedAt: '2026-11-28T18:00:00Z',
  ingredientsUpdatedBy: 'audit_staff',
  status: 'NEEDS_REVIEW',
  hits: [
    { substance: 'SESAME', tag: 'SESAME', evidence: 'tahini', precautionary: false },
    { substance: 'WHEAT', tag: 'WHEAT', evidence: 'pita', precautionary: false },
    { substance: 'PEANUT', tag: 'PEANUTS', evidence: 'May contain peanuts', precautionary: true },
  ],
  openFindings: [finding],
  precautionary: ['PEANUTS'],
  unsupported: [],
  history: [],
  ...overrides,
});

const cleanHummus = () =>
  hummus({
    tags: ['GLUTEN', 'SESAME'],
    status: 'CLEAN',
    openFindings: [],
    history: [
      { ...finding, status: 'FIXED', resolvedBy: 'audit_staff', note: 'Added the SESAME tag.' },
    ],
  });

const salad = () => ({
  foodId: 4,
  foodName: 'GARDEN SALAD',
  tags: [],
  ingredients: null,
  ingredientsUpdatedAt: null,
  ingredientsUpdatedBy: null,
  status: 'NO_INGREDIENTS',
  hits: [],
  openFindings: [],
  precautionary: [],
  unsupported: [],
  history: [],
});

describe('AllergenAudit', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    window.scrollTo = jest.fn();
    getAuditMenu.mockResolvedValue(menu);
    getAuditSummary.mockResolvedValue(summary());
  });

  test('shows the totals and every dish with its status', async () => {
    render(<AllergenAudit />);

    const totals = await screen.findByLabelText('Audit totals');
    expect(within(totals).getByText('2')).toBeInTheDocument();
    expect(within(totals).getByText(/dishes with ingredients/)).toBeInTheDocument();

    const table = screen.getByLabelText('Menu audit');
    expect(within(table).getByText('HUMMUS WRAP')).toBeInTheDocument();
    expect(within(table).getByText('Needs review')).toBeInTheDocument();
    expect(within(table).getByText('SESAME')).toBeInTheDocument();
    expect(within(table).getByText('No ingredients yet')).toBeInTheDocument();
    expect(within(table).getByText('none')).toBeInTheDocument();
  });

  test('opening a dish shows its findings, evidence, advisories and what was found', async () => {
    getDishAudit.mockResolvedValue(hummus());
    render(<AllergenAudit />);

    await userEvent.click(await screen.findByText('Open HUMMUS WRAP'));

    const panel = await screen.findByLabelText('Audit of HUMMUS WRAP');
    expect(getDishAudit).toHaveBeenCalledWith(3);
    expect(within(panel).getByText('Missing SESAME')).toBeInTheDocument();
    expect(within(panel).getByText(/found in: tahini/)).toBeInTheDocument();
    expect(
      within(panel).getByText(/May contain \(advisory, not added automatically\): PEANUTS/)
    ).toBeInTheDocument();
    expect(within(panel).getByLabelText('Ingredients')).toHaveValue(
      'chickpeas, tahini, pita. May contain peanuts.'
    );
    const found = within(panel).getByLabelText('Allergens found');
    expect(within(found).getByText('may contain: May contain peanuts')).toBeInTheDocument();
    expect(within(found).getByText('contains: tahini')).toBeInTheDocument();
    expect(within(panel).getByText(/Last saved by audit_staff/)).toBeInTheDocument();
  });

  test('opening a dish scrolls its panel into view, once per dish', async () => {
    getDishAudit.mockResolvedValueOnce(hummus()).mockResolvedValueOnce(salad());
    applyFix.mockResolvedValue(cleanHummus());
    render(<AllergenAudit />);

    await userEvent.click(await screen.findByText('Open HUMMUS WRAP'));
    await screen.findByLabelText('Audit of HUMMUS WRAP');
    await waitFor(() => expect(window.scrollTo).toHaveBeenCalledTimes(1));
    expect(window.scrollTo).toHaveBeenCalledWith({ top: 0, behavior: 'smooth' });

    await userEvent.click(screen.getByText('Add SESAME tag'));
    await screen.findByText(/Tag added/);
    expect(window.scrollTo).toHaveBeenCalledTimes(1);

    await userEvent.click(screen.getByText('Open GARDEN SALAD'));
    await screen.findByLabelText('Audit of GARDEN SALAD');
    await waitFor(() => expect(window.scrollTo).toHaveBeenCalledTimes(2));
  });

  test('the scroll stops below the sticky navigation bar', async () => {
    const nav = document.createElement('nav');
    nav.className = 'main-navigation';
    nav.getBoundingClientRect = () => ({ height: 64 });
    document.body.appendChild(nav);
    const originalRect = window.HTMLElement.prototype.getBoundingClientRect;
    window.HTMLElement.prototype.getBoundingClientRect = function rect() {
      return this.tagName === 'ARTICLE' ? { top: 500, height: 300 } : { top: 0, height: 0 };
    };
    nav.getBoundingClientRect = () => ({ height: 64 });
    window.scrollY = 200;
    getDishAudit.mockResolvedValue(hummus());
    render(<AllergenAudit />);

    await userEvent.click(await screen.findByText('Open HUMMUS WRAP'));
    await screen.findByLabelText('Audit of HUMMUS WRAP');

    // panel top 500 + scrolled 200, minus the 64px bar and a 16px gap
    await waitFor(() =>
      expect(window.scrollTo).toHaveBeenCalledWith({ top: 620, behavior: 'smooth' })
    );

    window.HTMLElement.prototype.getBoundingClientRect = originalRect;
    window.scrollY = 0;
    nav.remove();
  });

  test('saving ingredients audits the dish and reports the missing tags', async () => {
    getDishAudit.mockResolvedValue(salad());
    saveIngredients.mockResolvedValue({
      ...salad(),
      ingredients: 'greens, croutons',
      status: 'NEEDS_REVIEW',
      openFindings: [{ ...finding, id: 8, foodId: 4, tag: 'WHEAT', evidence: ['croutons'] }],
    });
    render(<AllergenAudit />);

    await userEvent.click(await screen.findByText('Open GARDEN SALAD'));
    const panel = await screen.findByLabelText('Audit of GARDEN SALAD');
    const saveButton = within(panel).getByText('Save and audit');
    expect(saveButton).toBeDisabled();
    expect(within(panel).queryByText('Audit again')).not.toBeInTheDocument();

    await userEvent.type(within(panel).getByLabelText('Ingredients'), 'greens, croutons');
    await userEvent.click(saveButton);

    expect(saveIngredients).toHaveBeenCalledWith(4, 'greens, croutons');
    expect(await screen.findByText('Saved. GARDEN SALAD is missing 1 tag.')).toBeInTheDocument();
    expect(screen.getByText('Missing WHEAT')).toBeInTheDocument();
    expect(getAuditMenu).toHaveBeenCalledTimes(2);
  });

  test('saving a clean dish says every allergen is tagged', async () => {
    getDishAudit.mockResolvedValue(salad());
    saveIngredients.mockResolvedValue({ ...salad(), ingredients: 'greens', status: 'CLEAN' });
    render(<AllergenAudit />);

    await userEvent.click(await screen.findByText('Open GARDEN SALAD'));
    await userEvent.type(await screen.findByLabelText('Ingredients'), 'greens');
    await userEvent.click(screen.getByText('Save and audit'));

    expect(
      await screen.findByText('Saved. Every allergen in GARDEN SALAD is tagged.')
    ).toBeInTheDocument();
  });

  test('adding the missing tag fixes the dish and shows it in the history', async () => {
    getDishAudit.mockResolvedValue(hummus());
    applyFix.mockResolvedValue(cleanHummus());
    render(<AllergenAudit />);

    await userEvent.click(await screen.findByText('Open HUMMUS WRAP'));
    await userEvent.click(await screen.findByText('Add SESAME tag'));

    expect(applyFix).toHaveBeenCalledWith(7);
    expect(
      await screen.findByText('Tag added. HUMMUS WRAP now declares: GLUTEN, SESAME.')
    ).toBeInTheDocument();
    const history = screen.getByLabelText('Finding history');
    expect(within(history).getByText(/SESAME: Fixed by audit_staff/)).toBeInTheDocument();
    expect(screen.queryByText('Missing SESAME')).not.toBeInTheDocument();
  });

  test('dismissing needs a reason and sends it', async () => {
    getDishAudit.mockResolvedValue(hummus());
    dismissFinding.mockResolvedValue(
      hummus({
        status: 'CLEAN',
        openFindings: [],
        history: [
          {
            ...finding,
            status: 'DISMISSED',
            resolvedBy: 'audit_staff',
            note: 'served on the side',
          },
        ],
      })
    );
    render(<AllergenAudit />);

    await userEvent.click(await screen.findByText('Open HUMMUS WRAP'));
    await userEvent.click(await screen.findByText('Dismiss SESAME'));
    const confirm = screen.getByText('Confirm dismiss');
    expect(confirm).toBeDisabled();

    await userEvent.type(screen.getByLabelText('Why does SESAME not apply?'), 'served on the side');
    await userEvent.click(confirm);

    expect(dismissFinding).toHaveBeenCalledWith(7, 'served on the side');
    expect(
      await screen.findByText('Finding dismissed. The reason is kept in the history.')
    ).toBeInTheDocument();
    expect(
      screen.getByText(/SESAME: Dismissed by audit_staff \(served on the side\)/)
    ).toBeInTheDocument();
  });

  test('cancelling a dismissal brings the buttons back', async () => {
    getDishAudit.mockResolvedValue(hummus());
    render(<AllergenAudit />);

    await userEvent.click(await screen.findByText('Open HUMMUS WRAP'));
    await userEvent.click(await screen.findByText('Dismiss SESAME'));
    await userEvent.click(screen.getByText('Cancel'));

    expect(screen.getByText('Dismiss SESAME')).toBeInTheDocument();
    expect(screen.queryByLabelText('Why does SESAME not apply?')).not.toBeInTheDocument();
    expect(dismissFinding).not.toHaveBeenCalled();
  });

  test('auditing again re-checks the open dish', async () => {
    getDishAudit.mockResolvedValue(hummus());
    auditDish.mockResolvedValue(hummus());
    render(<AllergenAudit />);

    await userEvent.click(await screen.findByText('Open HUMMUS WRAP'));
    await userEvent.click(await screen.findByText('Audit again'));

    expect(auditDish).toHaveBeenCalledWith(3);
    expect(await screen.findByText('Audited HUMMUS WRAP again.')).toBeInTheDocument();
  });

  test('auditing the whole menu reports what it found and refreshes the totals', async () => {
    auditWholeMenu.mockResolvedValue({
      dishesAudited: 8,
      dishesNeedingReview: 5,
      openFindings: 10,
      newFindings: 2,
    });
    getAuditSummary
      .mockResolvedValueOnce(summary())
      .mockResolvedValueOnce(summary({ withIngredients: 8, openFindings: 10 }));
    render(<AllergenAudit />);

    await userEvent.click(await screen.findByText('Audit whole menu'));

    expect(
      await screen.findByText('Audited 8 dishes: 5 need review, 10 open findings, 2 new.')
    ).toBeInTheDocument();
    await waitFor(() =>
      expect(within(screen.getByLabelText('Audit totals')).getByText('8')).toBeInTheDocument()
    );
  });

  test('auditing the whole menu also refreshes the open dish', async () => {
    getDishAudit.mockResolvedValueOnce(hummus()).mockResolvedValueOnce(cleanHummus());
    auditWholeMenu.mockResolvedValue({
      dishesAudited: 1,
      dishesNeedingReview: 0,
      openFindings: 0,
      newFindings: 0,
    });
    render(<AllergenAudit />);

    await userEvent.click(await screen.findByText('Open HUMMUS WRAP'));
    await screen.findByText('Missing SESAME');
    await userEvent.click(screen.getByText('Audit whole menu'));

    await waitFor(() => expect(getDishAudit).toHaveBeenCalledTimes(2));
    await waitFor(() => expect(screen.queryByText('Missing SESAME')).not.toBeInTheDocument());
  });

  test('shows the backend message when an action fails', async () => {
    getDishAudit.mockResolvedValue(hummus());
    applyFix.mockRejectedValue(new Error('This finding is already fixed.'));
    render(<AllergenAudit />);

    await userEvent.click(await screen.findByText('Open HUMMUS WRAP'));
    await userEvent.click(await screen.findByText('Add SESAME tag'));

    expect(await screen.findByText('This finding is already fixed.')).toBeInTheDocument();
  });

  test('shows the error when the menu cannot load', async () => {
    getAuditMenu.mockRejectedValue(new Error('Access is denied'));
    render(<AllergenAudit />);

    expect(await screen.findByText('Access is denied')).toBeInTheDocument();
  });

  test('says so when the menu is empty', async () => {
    getAuditMenu.mockResolvedValue([]);
    render(<AllergenAudit />);

    expect(await screen.findByText('No dishes on the menu yet.')).toBeInTheDocument();
  });

  test('lists tags with no ingredient behind them', async () => {
    getDishAudit.mockResolvedValue(hummus({ unsupported: ['PEANUTS'], precautionary: [] }));
    render(<AllergenAudit />);

    await userEvent.click(await screen.findByText('Open HUMMUS WRAP'));

    expect(
      await screen.findByText('Tags with no ingredient behind them: PEANUTS')
    ).toBeInTheDocument();
    expect(screen.queryByText(/May contain \(advisory/)).not.toBeInTheDocument();
  });
});
