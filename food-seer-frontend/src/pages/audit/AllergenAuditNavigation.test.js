import React from 'react';
import { render, screen } from '@testing-library/react';
import '@testing-library/jest-dom';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import Navigation from '../../components/Navigation';
import { getCurrentUser, getMyNotifications } from '../../services/api';

jest.mock('../../services/api', () => ({
  logout: jest.fn(),
  getCurrentUser: jest.fn(),
  getMyNotifications: jest.fn(),
}));

const renderNav = () =>
  render(
    <MemoryRouter initialEntries={['/order-management']}>
      <Navigation />
      <Routes>
        <Route path="/allergen-audit" element={<p>audit page</p>} />
        <Route path="*" element={<p>other page</p>} />
      </Routes>
    </MemoryRouter>
  );

describe('Navigation link to the allergen audit', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    getMyNotifications.mockResolvedValue([]);
  });

  test('staff see the link and it opens the audit page', async () => {
    getCurrentUser.mockResolvedValue({ username: 'audit_staff', role: 'ROLE_STAFF' });
    renderNav();

    await userEvent.click(await screen.findByText('🔎 Allergen Audit'));

    expect(await screen.findByText('audit page')).toBeInTheDocument();
  });

  test('admins see the link too', async () => {
    getCurrentUser.mockResolvedValue({ username: 'admin', role: 'ROLE_ADMIN' });
    renderNav();

    expect(await screen.findByText('🔎 Allergen Audit')).toBeInTheDocument();
  });

  test.each([
    ['ROLE_CUSTOMER', '🏠 Home'],
    ['ROLE_DRIVER', '🚚 Driver Dashboard'],
  ])('%s does not see the link', async (role, ownLink) => {
    getCurrentUser.mockResolvedValue({ username: 'someone', role });
    renderNav();

    expect(await screen.findByText(ownLink)).toBeInTheDocument();
    expect(screen.queryByText('🔎 Allergen Audit')).not.toBeInTheDocument();
  });
});
