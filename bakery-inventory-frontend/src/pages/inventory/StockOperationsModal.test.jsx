import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, expect, it, vi } from 'vitest';
import { StockOperationsModal } from './StockOperationsModal';
import { inventoryService } from '../../services/inventoryService';
import { supplierService } from '../../services/supplierService';

vi.mock('../../services/inventoryService', () => ({
  inventoryService: { purchaseStock: vi.fn(), recordDamage: vi.fn() },
}));
vi.mock('../../services/supplierService', () => ({ supplierService: { searchSuppliers: vi.fn() } }));

const product = { productId: 4, productName: 'Butter Croissant', quantity: 11, availableQuantity: 5, expiredQuantity: 6, minimumStock: 10 };

const open = (operationType) =>
  render(<StockOperationsModal product={product} operationType={operationType} onClose={vi.fn()} onSuccess={vi.fn()} />);

beforeEach(() => {
  vi.clearAllMocks();
  inventoryService.purchaseStock.mockResolvedValue({});
  supplierService.searchSuppliers.mockResolvedValue({ content: [{ id: 2, name: 'BakePro Supplies' }], page: {} });
});

it('sends the expiry date, cost and supplier of a delivery', async () => {
  open('PURCHASE');
  expect(screen.getByText('6')).toBeInTheDocument(); // expired units, next to total and available

  fireEvent.change(screen.getByLabelText(/Incoming Quantity/), { target: { value: '20' } });
  fireEvent.change(screen.getByLabelText(/Expiry Date/), { target: { value: '2099-01-05' } });
  fireEvent.change(screen.getByLabelText(/Cost per Unit/), { target: { value: '45.50' } });
  fireEvent.click(screen.getByRole('button', { name: /Not specified/ }));
  fireEvent.click(await screen.findByText('BakePro Supplies'));
  fireEvent.click(screen.getByRole('button', { name: 'Record Stock In' }));

  await waitFor(() =>
    expect(inventoryService.purchaseStock).toHaveBeenCalledExactlyOnceWith(4, {
      quantity: 20,
      reason: undefined,
      supplierId: 2,
      unitCost: 45.5,
      expiresOn: '2099-01-05',
    })
  );
});

it('records a delivery without those details, even if the suppliers could not be loaded', async () => {
  vi.spyOn(console, 'error').mockImplementation(() => {});
  supplierService.searchSuppliers.mockRejectedValue(new Error('offline'));
  open('PURCHASE');

  fireEvent.change(screen.getByLabelText(/Incoming Quantity/), { target: { value: '3' } });
  fireEvent.click(screen.getByRole('button', { name: 'Record Stock In' }));

  await waitFor(() => expect(inventoryService.purchaseStock).toHaveBeenCalledExactlyOnceWith(4, { quantity: 3 }));
});

it('asks for delivery details only when stock comes in', () => {
  open('DAMAGE');

  expect(screen.queryByLabelText(/Expiry Date/)).not.toBeInTheDocument();
  expect(supplierService.searchSuppliers).not.toHaveBeenCalled();
});
