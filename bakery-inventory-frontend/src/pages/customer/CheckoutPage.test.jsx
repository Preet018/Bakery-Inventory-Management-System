import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { CheckoutPage } from './CheckoutPage';
import { AuthProvider } from '../../context/AuthContext';
import { CartProvider } from '../../context/CartContext';
import { addressService } from '../../services/addressService';
import { orderService } from '../../services/orderService';
import { paymentService } from '../../services/paymentService';
import { productService } from '../../services/productService';
import { razorpayService } from '../../services/razorpayService';
import { saveSession } from '../../test/tokens';

vi.mock('../../services/addressService', () => ({ addressService: { getAllAddresses: vi.fn() } }));
vi.mock('../../services/orderService', () => ({ orderService: { createOrder: vi.fn() } }));
vi.mock('../../services/paymentService', () => ({ paymentService: { verifyAndConfirmPayment: vi.fn() } }));
vi.mock('../../services/productService', () => ({ productService: { getProductsByIds: vi.fn() } }));
vi.mock('../../services/razorpayService', () => ({ razorpayService: { openRazorpayCheckout: vi.fn() } }));

const bread = { id: 1, name: 'Sourdough', price: 120.5, availableQuantity: 5, quantity: 2 };
const home = { id: 11, label: 'HOME', addressLine: '1 Baker Street', isDefault: false };
const office = { id: 12, label: 'OFFICE', addressLine: '2 Mill Road', isDefault: true };

const minutesFromNow = (minutes) => new Date(Date.now() + minutes * 60_000).toISOString();
const unpaidOrder = (id, expiresAt = minutesFromNow(15)) => ({
  id,
  totalAmount: 241,
  expiresAt,
  payment: { id: id * 10, providerOrderId: `order_${id}`, providerKeyId: 'rzp_test_key', amount: 241, currency: 'INR' },
});

const Landing = ({ name }) => {
  const { state } = useLocation();
  return (
    <p>
      {name} {JSON.stringify(state)}
    </p>
  );
};

const renderCheckout = () =>
  render(
    <AuthProvider>
      <CartProvider>
        <MemoryRouter initialEntries={['/checkout']}>
          <Routes>
            <Route path="/checkout" element={<CheckoutPage />} />
            <Route path="/login" element={<Landing name="login page" />} />
            <Route path="/customer/orders" element={<Landing name="orders page" />} />
          </Routes>
        </MemoryRouter>
      </CartProvider>
    </AuthProvider>
  );

const payButton = () => screen.findByRole('button', { name: /Pay with Razorpay/ });
const enterPhoneAndPay = async (user, phone = '9876543210') => {
  await user.type(screen.getByLabelText(/Mobile Number/), phone);
  await user.click(await payButton());
};

/** The options and failure callback given to the most recently opened payment window. */
const paymentWindow = async (nth = 1) => {
  await waitFor(() => expect(razorpayService.openRazorpayCheckout).toHaveBeenCalledTimes(nth));
  const [options, onFailed] = razorpayService.openRazorpayCheckout.mock.lastCall;
  return { options, onFailed };
};

beforeEach(() => {
  vi.clearAllMocks();
  vi.spyOn(console, 'error').mockImplementation(() => {});
  // jsdom never loads images, so report the logo as failed and let checkout use its plain address.
  vi.stubGlobal(
    'Image',
    class {
      set src(_) {
        queueMicrotask(() => this.onerror());
      }
    }
  );
  saveSession({ username: 'asha', role: 'CUSTOMER' });
  localStorage.setItem('bakery_cart', JSON.stringify([bread]));
  productService.getProductsByIds.mockResolvedValue([bread]);
  addressService.getAllAddresses.mockResolvedValue([home, office]);
  orderService.createOrder.mockResolvedValue(unpaidOrder(501));
  razorpayService.openRazorpayCheckout.mockResolvedValue({});
});

describe('before paying', () => {
  it('sends a signed-out visitor to sign in, remembering where they were going', async () => {
    localStorage.removeItem('bakery_token');

    renderCheckout();

    expect(await screen.findByText(/login page.*"pathname":"\/checkout"/)).toBeInTheDocument();
  });

  it('selects the default address', async () => {
    renderCheckout();

    const [first, second] = await screen.findAllByRole('radio');
    expect(first).not.toBeChecked();
    expect(second).toBeChecked();
  });

  it('cannot pay without a saved address', async () => {
    addressService.getAllAddresses.mockResolvedValue([]);

    renderCheckout();

    expect(await screen.findByText('No Saved Delivery Addresses Found')).toBeInTheDocument();
    expect(await payButton()).toBeDisabled();
  });

  it('cannot pay for a product that sold out while it was in the cart', async () => {
    productService.getProductsByIds.mockResolvedValue([{ ...bread, availableQuantity: 0 }]);

    renderCheckout();

    expect(await screen.findByText('Cannot Proceed to Checkout')).toBeInTheDocument();
    expect(await payButton()).toBeDisabled();
  });

  it('asks for a full phone number before creating an order', async () => {
    const user = userEvent.setup();
    renderCheckout();
    await screen.findAllByRole('radio');

    await enterPhoneAndPay(user, '12345');

    expect(screen.getByText(/valid 10-digit contact phone number/)).toBeInTheDocument();
    expect(orderService.createOrder).not.toHaveBeenCalled();
  });
});

describe('paying', () => {
  it('creates the order and opens the payment window for the amount the backend set, in paise', async () => {
    const user = userEvent.setup();
    renderCheckout();
    await screen.findAllByRole('radio');

    await enterPhoneAndPay(user);

    const { options } = await paymentWindow();
    expect(orderService.createOrder).toHaveBeenCalledWith({
      contact: '9876543210',
      savedAddressId: 12,
      paymentMethod: 'CREDIT_CARD',
      items: [{ productId: 1, quantity: 2 }],
    });
    expect(options).toMatchObject({ key: 'rzp_test_key', order_id: 'order_501', amount: 24100, currency: 'INR' });
  });

  it('empties the cart and shows the order only after the backend confirms the payment', async () => {
    const user = userEvent.setup();
    let confirm;
    paymentService.verifyAndConfirmPayment.mockReturnValue(new Promise((resolve) => (confirm = resolve)));
    renderCheckout();
    await screen.findAllByRole('radio');
    await enterPhoneAndPay(user);
    const { options } = await paymentWindow();

    act(() => {
      options.handler({ razorpay_payment_id: 'pay_1', razorpay_order_id: 'order_501', razorpay_signature: 'sig' });
    });

    expect(await screen.findByText('Verifying Payment Signature...')).toBeInTheDocument();
    expect(JSON.parse(localStorage.getItem('bakery_cart'))).toHaveLength(1);
    expect(paymentService.verifyAndConfirmPayment).toHaveBeenCalledWith(5010, {
      razorpayPaymentId: 'pay_1',
      razorpayOrderId: 'order_501',
      razorpaySignature: 'sig',
    });

    await act(async () => confirm());

    expect(await screen.findByText(/orders page.*"orderId":501/)).toBeInTheDocument();
    expect(JSON.parse(localStorage.getItem('bakery_cart') ?? '[]')).toEqual([]);
  });

  it('keeps the cart when the backend rejects the payment', async () => {
    const user = userEvent.setup();
    paymentService.verifyAndConfirmPayment.mockRejectedValue({ response: { status: 400, data: { message: 'Invalid payment signature' } } });
    renderCheckout();
    await screen.findAllByRole('radio');
    await enterPhoneAndPay(user);
    const { options } = await paymentWindow();

    await act(() => options.handler({ razorpay_payment_id: 'pay_1', razorpay_order_id: 'order_501', razorpay_signature: 'bad' }));

    expect(screen.getByText('Invalid payment signature')).toBeInTheDocument();
    expect(JSON.parse(localStorage.getItem('bakery_cart'))).toHaveLength(1);
  });

  it('shows why an order could not be created and lets the customer try again', async () => {
    const user = userEvent.setup();
    orderService.createOrder.mockRejectedValue({ response: { status: 409, data: { message: 'Only 1 Sourdough left' } } });
    renderCheckout();
    await screen.findAllByRole('radio');

    await enterPhoneAndPay(user);

    expect(await screen.findByText('Only 1 Sourdough left')).toBeInTheDocument();
    expect(await payButton()).toBeEnabled();
    expect(razorpayService.openRazorpayCheckout).not.toHaveBeenCalled();
  });
});

describe('trying again after closing the payment window', () => {
  const closeWindow = async () => {
    const { options } = await paymentWindow();
    act(() => options.modal.ondismiss());
    expect(screen.getByText(/Payment window was closed/)).toBeInTheDocument();
  };

  it('pays for the same order while it still holds the stock', async () => {
    const user = userEvent.setup();
    renderCheckout();
    await screen.findAllByRole('radio');
    await enterPhoneAndPay(user);
    await closeWindow();

    await user.click(await payButton());

    const { options } = await paymentWindow(2);
    expect(options.order_id).toBe('order_501');
    expect(orderService.createOrder).toHaveBeenCalledOnce();
  });

  it('creates a new order once the hold has expired', async () => {
    const user = userEvent.setup();
    orderService.createOrder
      .mockResolvedValueOnce(unpaidOrder(501, minutesFromNow(-1)))
      .mockResolvedValueOnce(unpaidOrder(502));
    renderCheckout();
    await screen.findAllByRole('radio');
    await enterPhoneAndPay(user);
    await closeWindow();

    await user.click(await payButton());

    expect((await paymentWindow(2)).options.order_id).toBe('order_502');
  });

  it('creates a new order when the delivery address changes', async () => {
    const user = userEvent.setup();
    orderService.createOrder.mockResolvedValueOnce(unpaidOrder(501)).mockResolvedValueOnce(unpaidOrder(502));
    renderCheckout();
    const [homeRadio] = await screen.findAllByRole('radio');
    await enterPhoneAndPay(user);
    await closeWindow();

    await user.click(homeRadio);
    await user.click(await payButton());

    expect((await paymentWindow(2)).options.order_id).toBe('order_502');
    expect(orderService.createOrder.mock.lastCall[0].savedAddressId).toBe(11);
  });

  it('leaves the order open when the bank declines a payment', async () => {
    const user = userEvent.setup();
    renderCheckout();
    await screen.findAllByRole('radio');
    await enterPhoneAndPay(user);
    const { onFailed } = await paymentWindow();

    act(() => onFailed({ error: { description: 'Card declined' } }));

    expect(screen.getByText(/Payment Failed: Card declined/)).toBeInTheDocument();
    await user.click(await payButton());
    await paymentWindow(2);
    expect(orderService.createOrder).toHaveBeenCalledOnce();
  });
});
