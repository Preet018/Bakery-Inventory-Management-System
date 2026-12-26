import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, expect, it, vi } from 'vitest';
import { ReportsPage } from './ReportsPage';
import { AuthProvider } from '../../context/AuthContext';
import { dashboardService } from '../../services/dashboardService';
import { saveSession } from '../../test/tokens';

vi.mock('../../services/dashboardService', () => ({
  dashboardService: { getSales: vi.fn(), getWaste: vi.fn() },
}));

const sales = {
  revenue: 123456.5,
  orders: 3,
  averageOrderValue: 41152.17,
  days: [
    { date: '2026-12-24', revenue: 100000, orders: 1 },
    { date: '2026-12-25', revenue: 0, orders: 0 },
    { date: '2026-12-26', revenue: 23456.5, orders: 2 },
  ],
  bestSellers: [{ productId: 1, productName: 'Sourdough', units: 12, revenue: 1200 }],
};
const waste = {
  cost: 181,
  units: 15,
  unitsWithoutCost: 3,
  topProducts: [
    { productId: 2, productName: 'Apple Tart', units: 12, unitsWithoutCost: 2, cost: 181 },
    { productId: 3, productName: 'Old Bun', units: 1, unitsWithoutCost: 1, cost: 0 },
  ],
  expiredUnits: 4,
  expiringUnits: 9,
  expiringWithinDays: 3,
};

const open = (role) => {
  saveSession({ role });
  return render(
    <AuthProvider>
      <MemoryRouter>
        <ReportsPage />
      </MemoryRouter>
    </AuthProvider>
  );
};

const metric = (label) => screen.getByText(label, { selector: '.metric-label' }).closest('.metric-card');
const rowOf = (name) => screen.getByText(name).closest('tr');

beforeEach(() => {
  dashboardService.getSales.mockReset().mockResolvedValue(sales);
  dashboardService.getWaste.mockReset().mockResolvedValue(waste);
});

it('shows the admin sales and waste for the last 30 days', async () => {
  open('ADMIN');

  expect(await screen.findByRole('heading', { level: 1, name: 'Sales & Waste' })).toBeInTheDocument();
  await screen.findByText('Best Sellers');
  expect(dashboardService.getSales).toHaveBeenCalledWith(30);
  expect(dashboardService.getWaste).toHaveBeenCalledWith(30);
  expect(metric('Revenue')).toHaveTextContent('₹1,23,457');
  expect(metric('Average Order Value')).toHaveTextContent('₹41,152');
  expect(rowOf('Sourdough')).toHaveTextContent('12₹1,200.00');
});

it('never asks for sales on behalf of an inventory manager', async () => {
  open('INVENTORY_MANAGER');

  expect(await screen.findByText('Most Wasted Products')).toBeInTheDocument();
  expect(screen.getByRole('heading', { level: 1, name: 'Waste Report' })).toBeInTheDocument();
  expect(dashboardService.getSales).not.toHaveBeenCalled();
  expect(screen.queryByText('Revenue by Day')).not.toBeInTheDocument();
});

it('says which waste could not be priced', async () => {
  open('INVENTORY_MANAGER');
  await screen.findByText('Most Wasted Products');

  expect(metric('Waste Cost')).toHaveTextContent('₹181.00');
  expect(metric('Waste Cost')).toHaveTextContent('Leaves out 3 units with no recorded cost');
  expect(rowOf('Apple Tart')).toHaveTextContent('₹181.00 + 2 units with no recorded cost');
  expect(rowOf('Old Bun')).toHaveTextContent('Not recorded');
  expect(metric('Expired Units')).toHaveTextContent('4');
  expect(metric('Expiring Soon')).toHaveTextContent('9');
});

it('reads the chart day by day with the keyboard, and as a table', async () => {
  open('ADMIN');
  const chart = await screen.findByRole('img', { name: /highest day brought in ₹1,00,000.00/ });

  fireEvent.focus(chart);
  expect(within(chart).getByText('₹23,456.50')).toBeInTheDocument();
  expect(chart).toHaveTextContent('2 orders');
  fireEvent.keyDown(chart, { key: 'Home' });
  expect(within(chart).getByText('₹1,00,000.00')).toBeInTheDocument();
  expect(chart).toHaveTextContent('1 order');

  fireEvent.click(screen.getByRole('button', { name: 'Show Table' }));
  expect(screen.queryByRole('img', { name: /Revenue by day/ })).not.toBeInTheDocument();
  expect(screen.getByText('₹23,456.50')).toBeInTheDocument();
});

it('loads another period and ignores a slower answer for the one before', async () => {
  open('INVENTORY_MANAGER');
  await screen.findByText('Most Wasted Products');

  let answerSlowly;
  dashboardService.getWaste.mockImplementation((days) =>
    days === 7
      ? new Promise((resolve) => { answerSlowly = () => resolve({ ...waste, units: 777 }); })
      : Promise.resolve({ ...waste, units: 900 })
  );
  const choose = (from, to) => {
    fireEvent.click(screen.getByRole('button', { name: from }));
    fireEvent.click(screen.getByText(to, { selector: '.custom-select-option *' }));
  };
  choose('Last 30 days', 'Last 7 days');
  choose('Last 7 days', 'Last 90 days');
  await waitFor(() => expect(metric('Units Wasted')).toHaveTextContent('900'));

  answerSlowly();
  await Promise.resolve();
  expect(metric('Units Wasted')).toHaveTextContent('900');
});

it('explains an empty period and a failed load', async () => {
  dashboardService.getSales.mockResolvedValue({ ...sales, revenue: 0, orders: 0, averageOrderValue: null, bestSellers: [] });
  dashboardService.getWaste.mockResolvedValue({ ...waste, cost: 0, units: 0, unitsWithoutCost: 0, topProducts: [] });
  const { unmount } = open('ADMIN');
  expect(await screen.findByText('No Sales Yet')).toBeInTheDocument();
  expect(screen.getByText('Nothing Wasted')).toBeInTheDocument();
  expect(metric('Average Order Value')).toHaveTextContent('—');
  unmount();

  vi.spyOn(console, 'error').mockImplementation(() => {});
  dashboardService.getWaste.mockRejectedValue(new Error('down'));
  open('ADMIN');
  expect(await screen.findByText('Unable to load the report. Please try again.')).toBeInTheDocument();
});
