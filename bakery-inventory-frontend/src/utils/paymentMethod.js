const PAYMENT_METHOD_SHORT_LABELS = {
  CREDIT_CARD: 'Card',
  DEBIT_CARD: 'Card',
  CARD: 'Card',
  UPI: 'UPI',
  NET_BANKING: 'Net Banking',
  NETBANKING: 'Net Banking',
  WALLET: 'Wallet',
  COD: 'COD',
  CASH: 'Cash',
  RAZORPAY: 'Online',
};

const PAYMENT_METHOD_FULL_LABELS = {
  CREDIT_CARD: 'Credit / Debit Card',
  DEBIT_CARD: 'Debit Card',
  CARD: 'Credit / Debit Card',
  UPI: 'UPI Payment',
  NET_BANKING: 'Net Banking',
  NETBANKING: 'Net Banking',
  WALLET: 'Digital Wallet',
  COD: 'Cash on Delivery (COD)',
  CASH: 'Cash on Delivery',
  RAZORPAY: 'Online Payment (Razorpay)',
};

/** Short name for tables and badges. */
export const formatPaymentMethod = (rawMethod) => {
  if (!rawMethod) return 'COD';
  const upper = String(rawMethod).toUpperCase().trim();
  return PAYMENT_METHOD_SHORT_LABELS[upper] || rawMethod;
};

/** Full name for the order details. */
export const formatPaymentMethodFull = (rawMethod) => {
  if (!rawMethod) return 'Cash on Delivery (COD)';
  const upper = String(rawMethod).toUpperCase().trim();
  return PAYMENT_METHOD_FULL_LABELS[upper] || rawMethod;
};
