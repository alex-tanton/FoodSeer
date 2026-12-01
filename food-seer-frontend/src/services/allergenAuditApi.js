// Client for the ingredient allergen auditor endpoints (/api/audit). Staff and admins only.
const API_BASE_URL = 'http://localhost:8080';

const auditRequest = async (path, method = 'GET', body) => {
  const token = localStorage.getItem('token');
  const response = await fetch(`${API_BASE_URL}/api/audit${path}`, {
    method,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    ...(body !== undefined ? { body: JSON.stringify(body) } : {}),
  });

  if (!response.ok) {
    const details = await response.json().catch(() => ({}));
    throw new Error(details.message || 'The allergen audit request failed. Please try again.');
  }
  return response.json();
};

export const getAuditMenu = () => auditRequest('/dishes');

export const getDishAudit = (foodId) => auditRequest(`/dishes/${foodId}`);

export const saveIngredients = (foodId, ingredients) =>
  auditRequest(`/dishes/${foodId}/ingredients`, 'PUT', { ingredients });

export const auditDish = (foodId) => auditRequest(`/dishes/${foodId}/audit`, 'POST');

export const auditWholeMenu = () => auditRequest('/run', 'POST');

export const applyFix = (findingId) => auditRequest(`/findings/${findingId}/fix`, 'POST');

export const dismissFinding = (findingId, reason) =>
  auditRequest(`/findings/${findingId}/dismiss`, 'POST', { reason });

export const getAuditSummary = () => auditRequest('/summary');
