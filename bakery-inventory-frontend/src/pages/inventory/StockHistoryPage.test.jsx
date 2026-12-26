import { render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { expect, it, vi } from 'vitest';
import { StockHistoryPage } from './StockHistoryPage';
import { AuthProvider } from '../../context/AuthContext';
import { stockTransactionService } from '../../services/stockTransactionService';

vi.mock('../../services/stockTransactionService', () => ({ stockTransactionService: { searchTransactions: vi.fn() } }));

it('names who made each change, and says so when it was not recorded', async () => {
  const change = { productId: 1, productName: 'Sourdough', type: 'PURCHASE', quantity: 5, createdAt: '2026-12-26T10:00:00Z' };
  stockTransactionService.searchTransactions.mockResolvedValue({
    content: [
      { ...change, id: 2, reason: 'Morning delivery', changedBy: 'chahak' },
      { ...change, id: 1, reason: 'Opening stock', changedBy: null },
    ],
    page: { size: 50, number: 0, totalElements: 2, totalPages: 1 },
  });

  render(
    <AuthProvider>
      <MemoryRouter>
        <StockHistoryPage />
      </MemoryRouter>
    </AuthProvider>
  );

  const row = (text) => screen.getByText(text).closest('tr');
  await screen.findByText('Morning delivery');
  expect(within(row('Morning delivery')).getByText('chahak')).toBeInTheDocument();
  expect(within(row('Opening stock')).getByText('Not recorded')).toBeInTheDocument();
});
