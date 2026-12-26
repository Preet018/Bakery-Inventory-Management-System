import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, expect, it, vi } from 'vitest';
import { UserManagementPage } from './UserManagementPage';
import { AuthProvider } from '../../context/AuthContext';
import { adminService } from '../../services/adminService';
import { saveSession } from '../../test/tokens';

const open = async () => {
  saveSession({ role: 'ADMIN' });
  render(
    <AuthProvider>
      <MemoryRouter>
        <UserManagementPage />
      </MemoryRouter>
    </AuthProvider>
  );
  await screen.findByText('mia');
};
const button = (name) => screen.getByRole('button', { name });
const type = (label, value) => fireEvent.change(screen.getByLabelText(label), { target: { value } });

beforeEach(() => {
  vi.spyOn(adminService, 'getInventoryManagers').mockResolvedValue([
    { id: 11, username: 'mia', email: 'mia@example.com', active: true },
  ]);
});

it('deletes a manager only after the email, the code and a last confirmation', async () => {
  vi.spyOn(adminService, 'requestDeletionOtp').mockResolvedValue({ maskedEmail: 'b***@example.com' });
  vi.spyOn(adminService, 'verifyDeletionOtp').mockResolvedValue({ verificationToken: 'token-1' });
  const remove = vi.spyOn(adminService, 'confirmDeleteInventoryManager').mockResolvedValue();
  await open();

  fireEvent.click(button('Delete'));
  expect(button('Send Verification OTP')).toBeDisabled();
  type(/Registered Administrator Email/, 'boss@example.com');
  fireEvent.click(button('Send Verification OTP'));

  await screen.findByText('Enter Verification Code (Step 2 of 3)');
  expect(button(/Resend code in \d+s/)).toBeDisabled();
  type(/6-Digit Verification Code/, '123456');
  fireEvent.click(button('Verify OTP'));

  await screen.findByText('Confirm Permanent Deletion (Step 3 of 3)');
  expect(remove).not.toHaveBeenCalled();
  fireEvent.click(button('Permanently Delete'));

  expect(await screen.findByText('Inventory Manager "mia" was permanently deleted.')).toBeInTheDocument();
  expect(remove).toHaveBeenCalledWith(11, 'token-1');
});

it('deactivates a manager after asking', async () => {
  const deactivate = vi.spyOn(adminService, 'deactivateInventoryManager').mockResolvedValue();
  await open();

  fireEvent.click(button('Deactivate'));
  fireEvent.click(button('Confirm Deactivation'));

  expect(await screen.findByText('Inventory Manager "mia" was deactivated successfully.')).toBeInTheDocument();
  expect(deactivate).toHaveBeenCalledWith(11);
});

it('keeps what was typed when the register form is closed by mistake', async () => {
  await open();

  fireEvent.click(button('Register New Manager'));
  type(/Username/, 'sam');
  fireEvent.click(button('Close modal'));
  fireEvent.click(button('Register New Manager'));

  expect(screen.getByLabelText(/Username/)).toHaveValue('sam');
});
