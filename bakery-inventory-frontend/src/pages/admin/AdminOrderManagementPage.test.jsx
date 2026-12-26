import { fireEvent, render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, expect, it, vi } from 'vitest';
import { AdminOrderManagementPage } from './AdminOrderManagementPage';
import { AuthProvider } from '../../context/AuthContext';
import { orderService } from '../../services/orderService';
import { saveSession } from '../../test/tokens';

const order = (orderStatus) => ({
  id: 5,
  userId: 3,
  username: 'ana',
  orderStatus,
  totalAmount: 320,
  createdAt: '2026-12-20T10:00:00Z',
  deliveryAddress: '1 Baker Street',
  items: [{ id: 1, productId: 4, productName: 'Loaf', quantity: 2, unitPrice: 160, subtotal: 320 }],
  payment: { paymentStatus: 'PAID', paymentMethod: 'CREDIT_CARD' },
});

const open = async (role, status) => {
  vi.spyOn(orderService, 'searchOrders').mockResolvedValue({
    content: [order(status)],
    page: { number: 0, size: 20, totalElements: 1, totalPages: 1 },
  });
  saveSession({ role });
  render(
    <AuthProvider>
      <MemoryRouter>
        <AdminOrderManagementPage />
      </MemoryRouter>
    </AuthProvider>
  );
  fireEvent.click(await screen.findByRole('button', { name: 'View' }));
  return within(document.querySelector('.order-details-modal-container'));
};

beforeEach(() => {
  vi.spyOn(orderService, 'getStatusCounts').mockResolvedValue({ PLACED: 1 });
});

it('lets an inventory manager move an order to its next status', async () => {
  const update = vi.spyOn(orderService, 'updateOrderStatus').mockResolvedValue(order('CONFIRMED'));
  const details = await open('INVENTORY_MANAGER', 'PLACED');

  fireEvent.click(details.getByRole('button', { name: 'Confirm Order' }));
  expect(update).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Yes, Confirm Order' }));

  expect(await screen.findByText('Order #5 status updated to Confirmed.')).toBeInTheDocument();
  expect(update).toHaveBeenCalledWith(5, 'CONFIRMED');
});

it('shows the status read-only to an admin, who can still cancel', async () => {
  const cancel = vi.spyOn(orderService, 'cancelOrder').mockResolvedValue(order('CANCELLED'));
  const details = await open('ADMIN', 'PLACED');

  expect(details.getByText('Fulfillment Status:')).toBeInTheDocument();
  expect(details.queryByRole('button', { name: 'Confirm Order' })).toBeNull();

  fireEvent.click(details.getByRole('button', { name: 'Cancel Order' }));
  expect(screen.getByText(/A full refund of ₹320.00/)).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Yes, Cancel Order' }));

  await screen.findByText(/Order #5 has been cancelled successfully/);
  expect(cancel).toHaveBeenCalledWith(5);
});

it.each(['ADMIN', 'INVENTORY_MANAGER'])('offers %s no cancelling once baking has started', async (role) => {
  const details = await open(role, 'PROCESSING');

  expect(details.queryByRole('button', { name: 'Cancel Order' })).toBeNull();
  expect(screen.queryByRole('button', { name: 'Cancel' })).toBeNull();
});
