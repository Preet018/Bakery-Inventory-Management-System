import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, expect, it, vi } from 'vitest';
import { ProductManagementPage } from './ProductManagementPage';
import { AuthProvider } from '../../context/AuthContext';
import { categoryService } from '../../services/categoryService';
import { productService } from '../../services/productService';
import { supplierService } from '../../services/supplierService';
import { saveSession } from '../../test/tokens';

const pageOf = (content) => ({ content, page: { number: 0, size: 20, totalElements: content.length, totalPages: 1 } });
const bread = {
  id: 1,
  name: 'Sourdough',
  description: 'Crusty',
  price: 120.5,
  categoryId: 1,
  supplierId: 2,
  isActive: true,
  images: [{ id: 5, imagePath: 'a.jpg' }, { id: 6, imagePath: 'b.jpg' }],
};

const open = async () => {
  saveSession({ role: 'ADMIN' });
  render(
    <AuthProvider>
      <MemoryRouter>
        <ProductManagementPage />
      </MemoryRouter>
    </AuthProvider>
  );
  return screen.findByRole('heading', { level: 3, name: 'Sourdough' });
};
const type = (label, value) => fireEvent.change(screen.getByLabelText(label), { target: { value } });

beforeEach(() => {
  URL.createObjectURL = vi.fn(() => 'blob:preview');
  vi.spyOn(productService, 'searchProducts').mockResolvedValue(pageOf([bread]));
  vi.spyOn(categoryService, 'getAllCategories').mockResolvedValue([{ id: 1, name: 'Bread' }]);
  vi.spyOn(supplierService, 'searchSuppliers').mockResolvedValue(pageOf([{ id: 2, name: 'Royal Mills', isActive: true }]));
});

it('creates a product only once it has a name, a price and a picture', async () => {
  const create = vi.spyOn(productService, 'createProduct').mockResolvedValue({ ...bread, id: 9, name: 'Rye' });
  await open();

  fireEvent.click(screen.getByRole('button', { name: 'Create Product' }));
  const form = document.querySelector('.modal-form');
  fireEvent.submit(form);
  expect(screen.getByText('Product name is required')).toBeInTheDocument();
  expect(screen.getByText('Price must be greater than zero')).toBeInTheDocument();
  expect(screen.getByText('At least one product image is required')).toBeInTheDocument();
  expect(create).not.toHaveBeenCalled();

  const picture = new File(['x'], 'rye.png', { type: 'image/png' });
  type(/Product Name/, ' Rye ');
  type(/^Price/, '95');
  fireEvent.change(document.getElementById('create-images-input'), { target: { files: [picture] } });
  fireEvent.submit(form);

  expect(await screen.findByText('Product "Rye" created successfully.')).toBeInTheDocument();
  expect(create).toHaveBeenCalledWith({ name: 'Rye', description: null, price: 95, categoryId: 1, supplierId: 2 }, [picture]);
  expect(document.querySelector('.modal-form')).toBeNull();
});

it('edits the details of a product and keeps the form open when saving fails', async () => {
  const update = vi.spyOn(productService, 'updateProduct').mockRejectedValueOnce(new Error('down'));
  vi.spyOn(console, 'error').mockImplementation(() => {});
  await open();
  expect(screen.getByText('₹120.50')).toBeInTheDocument();

  fireEvent.click(screen.getByRole('button', { name: 'Edit Details' }));
  type(/Product Name/, 'Country Loaf');
  fireEvent.click(screen.getByRole('button', { name: 'Save Changes' }));
  await waitFor(() => expect(document.querySelector('.modal-form .error-alert')).not.toBeNull());
  expect(screen.getByLabelText(/Product Name/)).toHaveValue('Country Loaf');

  update.mockResolvedValueOnce({ ...bread, name: 'Country Loaf' });
  fireEvent.click(screen.getByRole('button', { name: 'Save Changes' }));
  expect(await screen.findByRole('heading', { level: 3, name: 'Country Loaf' })).toBeInTheDocument();
});

it('removes a picture after asking, but never the last one', async () => {
  const remove = vi.spyOn(productService, 'removeProductImage').mockResolvedValue();
  await open();

  fireEvent.click(screen.getByRole('button', { name: 'Manage product images' }));
  const gallery = document.querySelector('.gallery-modal');
  fireEvent.click(within(gallery).getAllByRole('button', { name: 'Remove' })[0]);
  fireEvent.click(screen.getByRole('button', { name: 'Confirm Delete' }));
  await within(gallery).findByText('Current Gallery Images (1)');
  expect(remove).toHaveBeenCalledWith(1, 5);

  fireEvent.click(within(gallery).getByRole('button', { name: 'Remove' }));
  expect(within(gallery).getByText('Cannot delete the only remaining image of a product.')).toBeInTheDocument();
  expect(remove).toHaveBeenCalledTimes(1);
});
