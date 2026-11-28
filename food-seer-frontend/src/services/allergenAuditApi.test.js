import {
  getAuditMenu,
  getDishAudit,
  saveIngredients,
  auditDish,
  auditWholeMenu,
  applyFix,
  dismissFinding,
  getAuditSummary,
} from './allergenAuditApi';

describe('allergenAuditApi', () => {
  beforeEach(() => {
    localStorage.setItem('token', 'test-token');
    global.fetch = jest.fn().mockResolvedValue({
      ok: true,
      json: async () => ({ success: true }),
    });
  });

  afterEach(() => {
    localStorage.clear();
    jest.restoreAllMocks();
    delete global.fetch;
  });

  test.each([
    [() => getAuditMenu(), '/dishes', 'GET'],
    [() => getDishAudit(3), '/dishes/3', 'GET'],
    [() => saveIngredients(3, 'tahini'), '/dishes/3/ingredients', 'PUT'],
    [() => auditDish(3), '/dishes/3/audit', 'POST'],
    [() => auditWholeMenu(), '/run', 'POST'],
    [() => applyFix(7), '/findings/7/fix', 'POST'],
    [() => dismissFinding(7, 'served on the side'), '/findings/7/dismiss', 'POST'],
    [() => getAuditSummary(), '/summary', 'GET'],
  ])('sends an authenticated audit request %#', async (call, path, method) => {
    await call();
    expect(fetch).toHaveBeenCalledWith(
      `http://localhost:8080/api/audit${path}`,
      expect.objectContaining({
        method,
        headers: expect.objectContaining({
          Authorization: 'Bearer test-token',
        }),
      })
    );
  });

  test('sends the ingredients and the dismissal reason as JSON', async () => {
    await saveIngredients(3, 'chickpeas, tahini');
    expect(JSON.parse(fetch.mock.calls[0][1].body)).toEqual({ ingredients: 'chickpeas, tahini' });

    await dismissFinding(7, 'We use tamari');
    expect(JSON.parse(fetch.mock.calls[1][1].body)).toEqual({ reason: 'We use tamari' });
  });

  test('sends no body on plain GET and POST requests', async () => {
    await getAuditMenu();
    await applyFix(7);
    expect(fetch.mock.calls[0][1].body).toBeUndefined();
    expect(fetch.mock.calls[1][1].body).toBeUndefined();
  });

  test('works without a saved token', async () => {
    localStorage.clear();
    await getAuditSummary();
    expect(fetch.mock.calls[0][1].headers.Authorization).toBeUndefined();
  });

  test('keeps the backend error message', async () => {
    global.fetch = jest.fn().mockResolvedValue({
      ok: false,
      json: async () => ({ message: 'Give a reason for dismissing this finding.' }),
    });

    await expect(dismissFinding(7, ' ')).rejects.toThrow(
      'Give a reason for dismissing this finding.'
    );
  });

  test('falls back to a general message when the error has no body', async () => {
    global.fetch = jest.fn().mockResolvedValue({
      ok: false,
      json: async () => {
        throw new Error('not json');
      },
    });

    await expect(getAuditMenu()).rejects.toThrow(
      'The allergen audit request failed. Please try again.'
    );
  });
});
