import { RefreshCw, CheckCircle2, XCircle, Clock } from 'lucide-react';
import { ORDER_STATUS_META } from './orderStatus';
import { formatPaymentMethod } from '../../utils/paymentMethod';

export const PaymentStatusBadge = ({ payment }) => {
  if (!payment) {
    return (
      <span className="payment-status-badge badge-payment-pending">
        <Clock size={12} /> Pending (COD)
      </span>
    );
  }
  const status = payment.paymentStatus || 'PENDING';
  const methodLabel = formatPaymentMethod(payment.paymentMethod);

  if (status === 'REFUNDED') {
    return (
      <span className="payment-status-badge badge-payment-refunded" title={`Refunded (${methodLabel})`}>
        <RefreshCw size={12} /> Refunded ({methodLabel})
      </span>
    );
  }
  if (status === 'SUCCESS' || status === 'PAID') {
    return (
      <span className="payment-status-badge badge-payment-success" title={`Method: ${methodLabel}`}>
        <CheckCircle2 size={12} /> Paid ({methodLabel})
      </span>
    );
  }
  if (status === 'REQUIRES_REFUND') {
    return (
      <span className="payment-status-badge badge-payment-pending" title={`Refund in progress (${methodLabel})`}>
        <Clock size={12} /> Refund in Progress ({methodLabel})
      </span>
    );
  }
  if (status === 'FAILED') {
    return (
      <span className="payment-status-badge badge-payment-failed" title={`Method: ${methodLabel}`}>
        <XCircle size={12} /> Failed ({methodLabel})
      </span>
    );
  }
  return (
    <span className="payment-status-badge badge-payment-pending" title={`Method: ${methodLabel}`}>
      <Clock size={12} /> Pending ({methodLabel})
    </span>
  );
};

export const OrderStatusBadge = ({ status }) => {
  const statusKey = status || 'PLACED';
  const meta = ORDER_STATUS_META[statusKey] || {
    label: statusKey,
    badgeClass: 'badge-order-placed',
    icon: <Clock size={13} />,
  };

  return (
    <span className={`order-status-badge ${meta.badgeClass}`}>
      {meta.icon}
      <span>{meta.label}</span>
    </span>
  );
};
