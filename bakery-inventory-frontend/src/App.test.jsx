import { render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import App from './App';
import { saveSession } from './test/tokens';

// Every request answers with an empty page: these tests are about who may open which page.
vi.mock('./api/axiosInstance', () => {
  const request = vi.fn(async () => ({ data: { content: [], page: {} } }));
  return {
    API_BASE_URL: 'http://localhost:8080',
    renewSession: vi.fn(async () => null),
    default: { get: request, post: request, put: request, patch: request, delete: request },
  };
});

const open = (path, role) => {
  if (role) saveSession({ role });
  window.history.replaceState(null, '', path);
  render(<App />);
};

beforeEach(() => {
  vi.spyOn(console, 'error').mockImplementation(() => {});
});

describe('page access', () => {
  it.each([
    ['ADMIN', '/admin', 'Admin Control Center'],
    ['ADMIN', '/admin/products', 'Product Management'],
    ['ADMIN', '/admin/categories', 'Category Management'],
    ['ADMIN', '/admin/users', 'User Account Administration'],
    ['ADMIN', '/admin/orders', 'Customer Order Management'],
    ['ADMIN', '/inventory/manage', 'Manage Bakery Inventory'],
    ['ADMIN', '/reports', 'Sales & Waste'],
    ['INVENTORY_MANAGER', '/reports', 'Waste Report'],
    ['INVENTORY_MANAGER', '/inventory/dashboard', 'Inventory Operations Center'],
    ['INVENTORY_MANAGER', '/inventory/orders', 'Customer Order Management'],
    ['INVENTORY_MANAGER', '/inventory/batches', 'Stock Batches & Expiry'],
    ['INVENTORY_MANAGER', '/inventory/history', 'Stock Transaction Audit Logs'],
    ['INVENTORY_MANAGER', '/inventory/suppliers', 'Supplier Management'],
    ['CUSTOMER', '/account', 'My Account'],
  ])('%s can open %s', async (role, path, heading) => {
    open(path, role);

    expect(await screen.findByRole('heading', { level: 1, name: heading }, { timeout: 5000 })).toBeInTheDocument();
  });

  it.each([
    ['CUSTOMER', '/admin'],
    ['CUSTOMER', '/reports'],
    ['CUSTOMER', '/inventory/manage'],
    ['INVENTORY_MANAGER', '/admin/users'],
    ['INVENTORY_MANAGER', '/admin/products'],
    ['ADMIN', '/checkout'],
  ])('%s cannot open %s', async (role, path) => {
    open(path, role);

    expect(await screen.findByRole('heading', { name: 'Access Denied' })).toBeInTheDocument();
  });

  it.each(['/admin', '/inventory/manage', '/checkout', '/account'])('a visitor opening %s is sent to sign in', async (path) => {
    open(path);

    await vi.waitFor(() => expect(window.location.pathname).toBe('/login'));
  });

  it('an unknown address goes to the home page', async () => {
    open('/no-such-page');

    await vi.waitFor(() => expect(window.location.pathname).toBe('/'));
  });
});
