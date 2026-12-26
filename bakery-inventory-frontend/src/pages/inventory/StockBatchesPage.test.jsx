import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, expect, it, vi } from 'vitest';
import { StockBatchesPage } from './StockBatchesPage';
import { AuthProvider } from '../../context/AuthContext';
import { inventoryService } from '../../services/inventoryService';

vi.mock('../../services/inventoryService', () => ({
  inventoryService: { getBatches: vi.fn(), writeOffBatch: vi.fn() },
}));

const batch = {
  id: 1,
  productId: 10,
  productName: 'Sourdough',
  supplierId: null,
  supplierName: null,
  quantity: 6,
  unitCost: null,
  expiresOn: null,
  daysLeft: null,
  receivedAt: '2026-12-24T10:00:00Z',
};
const expired = { ...batch, id: 11, supplierName: 'Golden Grain', unitCost: 65, expiresOn: '2026-12-25', daysLeft: -1 };

const pageOf = (content, number = 0, totalPages = 1) => ({
  content,
  page: { size: 20, number, totalElements: content.length, totalPages },
});

const open = () =>
  render(
    <AuthProvider>
      <MemoryRouter>
        <StockBatchesPage />
      </MemoryRouter>
    </AuthProvider>
  );

const rowOf = (id) => screen.getByText(`#${id}`).closest('tr');

beforeEach(() => {
  inventoryService.getBatches.mockReset();
  inventoryService.writeOffBatch.mockReset();
});

it('opens on batches expiring soon and says how long each has left', async () => {
  inventoryService.getBatches.mockResolvedValue(
    pageOf([
      expired,
      { ...expired, id: 12, daysLeft: 0 },
      { ...expired, id: 13, daysLeft: 1 },
      { ...expired, id: 14, daysLeft: 9 },
      { ...batch, id: 15 },
    ])
  );
  open();

  await screen.findByText('#11');
  expect(inventoryService.getBatches).toHaveBeenCalledWith({ page: 0, q: '', expiringWithin: 3 });
  expect(within(rowOf(11)).getByText('Expired')).toBeInTheDocument();
  expect(within(rowOf(11)).getByText('₹65.00')).toBeInTheDocument();
  // The date the batch carries, whatever time zone the browser is in.
  expect(within(rowOf(11)).getByText(new Date(2026, 11, 25).toLocaleDateString())).toBeInTheDocument();
  expect(within(rowOf(12)).getByText('Last day today')).toBeInTheDocument();
  expect(within(rowOf(13)).getByText('1 day left')).toBeInTheDocument();
  expect(within(rowOf(14)).getByText('9 days left')).toBeInTheDocument();
  expect(within(rowOf(15)).getByText('No expiry date')).toBeInTheDocument();
  expect(within(rowOf(15)).getAllByText('Not recorded')).toHaveLength(2);
});

it('writes a batch off only after it is confirmed, then reloads the list', async () => {
  inventoryService.getBatches.mockResolvedValueOnce(pageOf([expired])).mockResolvedValue(pageOf([]));
  inventoryService.writeOffBatch.mockResolvedValue({});
  open();

  fireEvent.click(await screen.findByRole('button', { name: 'Write Off' }));
  fireEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Cancel' }));
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  expect(inventoryService.writeOffBatch).not.toHaveBeenCalled();

  fireEvent.click(screen.getByRole('button', { name: 'Write Off' }));
  const dialog = screen.getByRole('dialog');
  expect(within(dialog).getByText('6 units')).toBeInTheDocument();
  expect(within(dialog).queryByText(/can still be sold/)).not.toBeInTheDocument();
  fireEvent.click(within(dialog).getByRole('button', { name: 'Yes, Write Off' }));

  expect(await screen.findByText('Batch #11 of Sourdough was written off.')).toBeInTheDocument();
  expect(inventoryService.writeOffBatch).toHaveBeenCalledExactlyOnceWith(11);
  expect(await screen.findByText('Nothing Expiring Soon')).toBeInTheDocument();
});

it('warns about a batch that has not expired and shows why it could not be written off', async () => {
  inventoryService.getBatches.mockResolvedValue(pageOf([{ ...expired, daysLeft: 2 }]));
  inventoryService.writeOffBatch.mockRejectedValue({
    response: { status: 409, data: { message: 'Units are held by unpaid orders' } },
  });
  open();

  fireEvent.click(await screen.findByRole('button', { name: 'Write Off' }));
  const dialog = screen.getByRole('dialog');
  expect(within(dialog).getByText(/can still be sold/)).toBeInTheDocument();
  fireEvent.click(within(dialog).getByRole('button', { name: 'Yes, Write Off' }));

  expect(await within(dialog).findByText('Units are held by unpaid orders')).toBeInTheDocument();
  expect(screen.getByText('#11')).toBeInTheDocument();
});

it('steps back a page when the last batch on it is gone', async () => {
  let writtenOff = false;
  inventoryService.getBatches.mockImplementation(async ({ page }) => {
    if (page === 0) return pageOf([expired], 0, writtenOff ? 1 : 2);
    return pageOf(writtenOff ? [] : [{ ...expired, id: 31 }], 1, writtenOff ? 1 : 2);
  });
  inventoryService.writeOffBatch.mockImplementation(async () => {
    writtenOff = true;
  });
  open();

  fireEvent.click(await screen.findByRole('button', { name: 'Next page' }));
  await screen.findByText('#31');
  fireEvent.click(screen.getByRole('button', { name: 'Write Off' }));
  fireEvent.click(screen.getByRole('button', { name: 'Yes, Write Off' }));

  await screen.findByText('#11');
  await waitFor(() => expect(screen.queryByText('#31')).not.toBeInTheDocument());
});
