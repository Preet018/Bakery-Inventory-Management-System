import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, expect, it, vi } from 'vitest';
import { SupplierManagementPage } from './SupplierManagementPage';
import { AuthProvider } from '../../context/AuthContext';
import { supplierService } from '../../services/supplierService';
import { saveSession } from '../../test/tokens';

vi.mock('../../components/address/GoogleMapLocationPicker', () => ({ GoogleMapLocationPicker: () => null }));

const mills = {
  id: 1,
  name: 'Royal Mills',
  email: 'orders@mills.example',
  phone: '9876543210',
  isActive: true,
  address: '[Factory] Unit 4, Mumbai, Maharashtra, PIN: 400093',
};

const open = async () => {
  saveSession({ role: 'INVENTORY_MANAGER' });
  render(
    <AuthProvider>
      <MemoryRouter>
        <SupplierManagementPage />
      </MemoryRouter>
    </AuthProvider>
  );
  await screen.findByText('Royal Mills');
};
const button = (name) => screen.getByRole('button', { name });
const type = (label, value) => fireEvent.change(screen.getByLabelText(label), { target: { value } });

beforeEach(() => {
  vi.spyOn(supplierService, 'searchSuppliers').mockResolvedValue({
    content: [mills],
    page: { number: 0, size: 20, totalElements: 1, totalPages: 1 },
  });
});

it('registers a supplier with its address put together from the parts', async () => {
  const create = vi.spyOn(supplierService, 'createSupplier').mockResolvedValue({});
  await open();

  fireEvent.click(button('Add Supplier'));
  type(/Company Name/, ' Fresh Dairy ');
  fireEvent.click(button('Office'));
  type(/Street & Area/, '12 Mill Road');
  type('City', 'Pune');
  type('PIN Code', '411001');
  fireEvent.click(button('Register Supplier'));

  expect(await screen.findByText('Supplier "Fresh Dairy" registered successfully.')).toBeInTheDocument();
  expect(create).toHaveBeenCalledWith({
    name: 'Fresh Dairy',
    email: undefined,
    phone: undefined,
    address: '[Office] 12 Mill Road, Pune, PIN: 411001',
  });
});

it('takes the stored address apart for editing', async () => {
  const update = vi.spyOn(supplierService, 'updateSupplier').mockResolvedValue({});
  await open();

  fireEvent.click(button('Edit'));
  expect(button('Factory')).toHaveClass('active');
  expect(screen.getByLabelText(/Street & Area/)).toHaveValue('Unit 4');
  expect(screen.getByLabelText('State')).toHaveValue('Maharashtra');
  type('City', 'Thane');
  fireEvent.click(button('Save Changes'));

  await screen.findByText('Supplier "Royal Mills" updated successfully.');
  expect(update).toHaveBeenCalledWith(1, expect.objectContaining({
    address: '[Factory] Unit 4, Thane, Maharashtra, PIN: 400093',
  }));
});

it('says which field stops a supplier from being saved', async () => {
  const create = vi.spyOn(supplierService, 'createSupplier').mockResolvedValue({});
  await open();

  fireEvent.click(button('Add Supplier'));
  type(/Company Name/, 'Fresh Dairy');
  type('Phone Number', '12345');
  type('PIN Code', '411');
  fireEvent.click(button('Register Supplier'));
  expect(screen.getByText('Phone number must be a valid 10-digit mobile number')).toBeInTheDocument();
  expect(screen.getByText('PIN code must be 6 digits')).toBeInTheDocument();
  expect(create).not.toHaveBeenCalled();

  type('Phone Number', '+91 98765-43210');
  type('PIN Code', '411001');
  expect(document.querySelector('.field-error-text')).toBeNull();
  fireEvent.click(button('Register Supplier'));

  await screen.findByText('Supplier "Fresh Dairy" registered successfully.');
  expect(create).toHaveBeenCalledWith(expect.objectContaining({ phone: '9876543210' }));
});

it('deactivates a supplier after asking', async () => {
  const deactivate = vi.spyOn(supplierService, 'deactivateSupplier').mockResolvedValue({});
  await open();

  fireEvent.click(button('Deactivate'));
  expect(deactivate).not.toHaveBeenCalled();
  fireEvent.click(button('Yes, Deactivate'));

  expect(await screen.findByText('Supplier "Royal Mills" has been deactivated.')).toBeInTheDocument();
  expect(deactivate).toHaveBeenCalledWith(1);
});
