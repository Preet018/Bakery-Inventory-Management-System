import { Eye, XCircle, Phone, User } from 'lucide-react';
import { OrderStatusBadge, PaymentStatusBadge } from './OrderBadges';
import { CANCELLABLE_STATUSES } from './orderStatus';

/** One page of customer orders, with the actions for each. */
export const OrdersTable = ({ orders, total, busy, onCancel, onView }) => {
  return (
    <div className="table-responsive card inventory-table-card">
      <div className="table-header-strip">
        <span className="table-count-label">
          Showing&nbsp;<strong>{orders.length}</strong>&nbsp;of&nbsp;<strong>{total}</strong>&nbsp;orders
        </span>
      </div>

      <table className="inventory-table admin-orders-table">
        <thead>
          {/* Balanced column widths utilizing middle space for actions and eliminating right boundary overflow */}
          <tr>
            <th style={{ width: '8%' }}>Order ID</th>
            <th style={{ width: '12%' }}>Date & Time</th>
            <th style={{ width: '14%' }}>Customer</th>
            <th style={{ width: '18%' }}>Items Summary</th>
            <th style={{ width: '8%' }}>Total</th>
            <th style={{ width: '13%' }}>Payment</th>
            <th style={{ width: '11%' }}>Status</th>
            <th style={{ width: '16%' }} className="actions-column-header">
              Actions
            </th>
          </tr>
        </thead>
        <tbody>
          {orders.map((order) => {
            const currentStatus = order.orderStatus || order.status || 'PLACED';

            const itemsCount = (order.items || []).reduce((acc, item) => acc + (item.quantity || 1), 0);
            const firstItem = order.items?.[0];

            const dateObj = new Date(order.createdAt || Date.now());
            const formattedDate = dateObj.toLocaleDateString('en-IN', {
              day: '2-digit',
              month: 'short',
              year: 'numeric',
            });
            const formattedTime = dateObj.toLocaleTimeString('en-IN', {
              hour: '2-digit',
              minute: '2-digit',
            });

            return (
              <tr key={order.id} className="inventory-row">
                {/* Order ID */}
                <td>
                  <span className="tx-id-badge">#{order.id}</span>
                </td>

                {/* Date & Time */}
                <td>
                  <div className="order-table-datetime">
                    <span className="datetime-date">{formattedDate}</span>
                    <span className="datetime-time text-muted">{formattedTime}</span>
                  </div>
                </td>

                {/* Customer / Contact */}
                <td>
                  <div className="order-customer-cell">
                    <div className="flex items-center gap-1 font-semibold text-dark">
                      <User size={13} className="text-muted flex-shrink-0" />
                      <span>{order.username || `Customer #${order.userId}`}</span>
                    </div>
                    {order.contact && (
                      <div className="flex items-center gap-1 text-muted text-xs mt-0.5">
                        <Phone size={12} className="flex-shrink-0" />
                        <span>{order.contact}</span>
                      </div>
                    )}
                  </div>
                </td>

                {/* Items Summary */}
                <td>
                  <div className="order-items-summary-cell">
                    <span className="items-count-tag">
                      {itemsCount} {itemsCount === 1 ? 'item' : 'items'}
                    </span>
                    <span className="items-names-preview" title={(order.items || []).map((i) => `${i.productName || `Product #${i.productId}`} (x${i.quantity})`).join(', ')}>
                      {firstItem ? firstItem.productName || `Product #${firstItem.productId}` : 'Items'}
                      {order.items?.length > 1 && ` +${order.items.length - 1} more`}
                    </span>
                  </div>
                </td>

                {/* Total Amount */}
                <td>
                  <span className="order-total-amount">
                    ₹{Number(order.totalAmount || 0).toFixed(2)}
                  </span>
                </td>

                {/* Payment Status */}
                <td>
                  <PaymentStatusBadge payment={order.payment} />
                </td>

                {/* Status Badge */}
                <td>
                  <OrderStatusBadge status={currentStatus} />
                </td>

                {/* Actions */}
                <td className="actions-cell">
                  <div className="action-buttons-group">
                    {/* Direct Cancel button in table Actions column for eligible orders (PENDING_PAYMENT, PLACED, CONFIRMED) */}
                    {CANCELLABLE_STATUSES.includes(currentStatus) && (
                      <button
                        type="button"
                        onClick={() => onCancel(order)}
                        className="btn-sm btn-danger"
                        title="Cancel this order"
                        disabled={busy}
                      >
                        <XCircle size={13} style={{ marginRight: '4px' }} /> Cancel
                      </button>
                    )}

                    <button
                      type="button"
                      onClick={() => onView(order)}
                      className="btn-sm btn-secondary btn-order-inspect"
                      title="View complete order invoice & details"
                    >
                      <Eye size={13} style={{ marginRight: '4px' }} /> View
                    </button>
                  </div>
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
};
