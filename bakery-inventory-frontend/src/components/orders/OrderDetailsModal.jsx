import {
  ShoppingBag,
  X,
  CheckCircle2,
  XCircle,
  Package,
  MapPin,
  CreditCard,
  AlertCircle,
  ArrowRight,
  ShieldCheck,
} from 'lucide-react';
import { OrderStatusBadge, PaymentStatusBadge } from './OrderBadges';
import { CANCELLABLE_STATUSES, ORDER_LIFECYCLE_STEPS, ORDER_STATUS_META } from './orderStatus';
import { formatPaymentMethodFull } from '../../utils/paymentMethod';

/**
 * Everything about one order. With `canAdvance` (inventory managers) it also moves the order to its next
 * status; otherwise the status is read-only and only cancelling is offered.
 */
export const OrderDetailsModal = ({ order, error, busy, canAdvance, onAdvance, onCancel, onClose }) => {
  return (
    <div className="modal-overlay" onClick={onClose}>
      <div
        className="modal-container card backoffice-modal order-details-modal-container"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Modal Header */}
        <div className="modal-header">
          <div className="modal-header-info">
            <div className="modal-header-icon-title">
              <ShoppingBag className="text-primary" size={20} />
              <h3>Order Details #{order.id}</h3>
              <OrderStatusBadge status={order.orderStatus || order.status} />
            </div>
            <p className="modal-subtitle">
              Placed on {new Date(order.createdAt || Date.now()).toLocaleString('en-IN')} &bull; Customer #{order.userId}
            </p>
          </div>
          <button
            onClick={onClose}
            className="modal-close-btn"
            aria-label="Close order details"
          >
            <X size={20} />
          </button>
        </div>

        {error && (
          <div className="error-alert mb-3">
            <AlertCircle size={16} />
            <span>{error}</span>
          </div>
        )}

        <div className="order-details-modal-body">
          {/* Order Lifecycle Progress Stepper */}
          {((order.orderStatus || order.status) !== 'CANCELLED') && (
            <div className="order-stepper-card">
              <div className="order-stepper">
                {ORDER_LIFECYCLE_STEPS.map((step, idx) => {
                  const currentStatus = order.orderStatus || order.status || 'PLACED';
                  const currentIdx = ORDER_LIFECYCLE_STEPS.indexOf(currentStatus);
                  const isCompleted = currentIdx > idx;
                  const isCurrent = currentIdx === idx;

                  return (
                    <div
                      key={step}
                      className={`stepper-step ${isCompleted ? 'step-completed' : ''} ${
                        isCurrent ? 'step-current' : ''
                      }`}
                    >
                      <div className="stepper-circle">
                        {isCompleted ? (
                          <CheckCircle2 size={14} />
                        ) : (
                          <span>{idx + 1}</span>
                        )}
                      </div>
                      <span className="stepper-label">
                        {ORDER_STATUS_META[step]?.label || step}
                      </span>
                      {idx < ORDER_LIFECYCLE_STEPS.length - 1 && (
                        <div className={`stepper-line ${isCompleted ? 'line-completed' : ''}`} />
                      )}
                    </div>
                  );
                })}
              </div>
            </div>
          )}

          {/* Grid 2-Column: Customer/Delivery Details + Payment Summary */}
          <div className="modal-form-grid-2 mb-3">
            {/* Delivery & Customer Info Card */}
            <div className="order-info-panel-card">
              <h4 className="panel-card-title">
                <MapPin size={15} className="text-primary" /> Delivery & Customer Info
              </h4>
              <div className="panel-card-content">
                <div className="info-row">
                  <span className="info-label">Customer:</span>
                  <span className="info-value font-semibold">
                    {order.username || `Customer #${order.userId}`}
                  </span>
                </div>
                {order.contact && (
                  <div className="info-row">
                    <span className="info-label">Contact Number:</span>
                    <span className="info-value">{order.contact}</span>
                  </div>
                )}
                <div className="info-row">
                  <span className="info-label">Delivery Address:</span>
                  <span className="info-value">
                    {order.deliveryAddress || 'Standard Delivery'}
                    {order.deliveryLandmark && ` (Near ${order.deliveryLandmark})`}
                  </span>
                </div>
                {(order.deliveryCity || order.deliveryState || order.deliveryPostalCode) && (
                  <div className="info-row">
                    <span className="info-label">City, State & PIN:</span>
                    <span className="info-value">
                      {[
                        order.deliveryCity,
                        order.deliveryState,
                        order.deliveryPostalCode ? `PIN: ${order.deliveryPostalCode}` : null,
                      ]
                        .filter(Boolean)
                        .join(', ')}
                    </span>
                  </div>
                )}
              </div>
            </div>

            {/* Payment & Financials Card */}
            <div className="order-info-panel-card">
              <h4 className="panel-card-title">
                <CreditCard size={15} className="text-primary" /> Payment Summary
              </h4>
              <div className="panel-card-content">
                <div className="info-row">
                  <span className="info-label">Payment Method:</span>
                  <span className="info-value font-semibold">
                    {formatPaymentMethodFull(order.payment?.paymentMethod)}
                  </span>
                </div>
                <div className="info-row">
                  <span className="info-label">Payment Status:</span>
                  <span className="info-value"><PaymentStatusBadge payment={order.payment} /></span>
                </div>
                {order.payment?.providerPaymentId && (
                  <div className="info-row">
                    <span className="info-label">Payment ID:</span>
                    <span className="info-value font-mono text-xs">
                      {order.payment.providerPaymentId}
                    </span>
                  </div>
                )}
                <div className="info-row">
                  <span className="info-label">Total Amount:</span>
                  <span className="info-value order-modal-grand-total">
                    ₹{Number(order.totalAmount || 0).toFixed(2)}
                  </span>
                </div>
              </div>
            </div>
          </div>

          {/* Ordered Items Table */}
          <div className="order-items-table-section">
            <h4 className="panel-card-title mb-2">
              <Package size={15} className="text-primary" /> Ordered Bakery Items ({order.items?.length || 0})
            </h4>

            <table className="items-summary-table">
              <thead>
                <tr>
                  <th style={{ width: '46%' }}>Product Item</th>
                  <th style={{ width: '18%' }} className="text-right">Unit Price</th>
                  <th style={{ width: '16%' }} className="text-center">Quantity</th>
                  <th style={{ width: '20%' }} className="text-right">Subtotal</th>
                </tr>
              </thead>
              <tbody>
                {(order.items || []).map((item, idx) => {
                  const itemName = item.productName || `Product #${item.productId}`;

                  return (
                    <tr key={item.id || idx}>
                      <td>
                        <div className="item-preview-cell">
                          <div className="item-preview-placeholder">
                            <Package size={16} />
                          </div>
                          <div className="item-preview-text">
                            <span className="item-preview-name" title={itemName}>
                              {itemName}
                            </span>
                          </div>
                        </div>
                      </td>
                      <td className="text-right font-medium">
                        ₹{Number(item.unitPrice || 0).toFixed(2)}
                      </td>
                      <td className="text-center font-bold">
                        {item.quantity}
                      </td>
                      <td className="text-right font-bold text-dark">
                        ₹{Number(item.subtotal || (item.unitPrice * item.quantity) || 0).toFixed(2)}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
              <tfoot>
                <tr>
                  <td colSpan={3} className="text-right font-bold">
                    Grand Total:
                  </td>
                  <td className="text-right font-bold text-primary text-lg">
                    ₹{Number(order.totalAmount || 0).toFixed(2)}
                  </td>
                </tr>
              </tfoot>
            </table>
          </div>

          {/* Fulfillment Actions & Status Panel (Role-based) */}
          {canAdvance ? (
            /* Inventory Manager Active Fulfillment Workflow Panel */
            <div className="order-workflow-action-panel mt-4">
              <div className="workflow-panel-info">
                <span className="workflow-panel-title">Order Status Workflow</span>
                <span className="workflow-panel-desc">
                  {ORDER_STATUS_META[order.orderStatus || order.status]?.description}
                </span>
              </div>

              <div className="workflow-panel-actions">
                {(() => {
                  const currentStatus = order.orderStatus || order.status || 'PLACED';
                  const statusMeta = ORDER_STATUS_META[currentStatus] || ORDER_STATUS_META.PLACED;
                  const nextAction = statusMeta.nextAction;

                  return (
                    <>
                      {nextAction && (
                        <button
                          type="button"
                          className={`btn-primary ${nextAction.btnClass}`}
                          onClick={() =>
                            onAdvance(
                              order,
                              nextAction.targetStatus,
                              nextAction.actionLabel
                            )
                          }
                          disabled={busy}
                        >
                          <ArrowRight size={16} />
                          <span>{nextAction.actionLabel}</span>
                        </button>
                      )}

                      {statusMeta.allowCancel && (
                        <button
                          type="button"
                          className="btn-danger"
                          onClick={() => onCancel(order)}
                          disabled={busy}
                        >
                          <XCircle size={16} />
                          <span>Cancel Order</span>
                        </button>
                      )}

                      {!nextAction && !statusMeta.allowCancel && (
                        <span className="terminal-status-notice">
                          <CheckCircle2 size={16} className="text-success" />
                          <span>This order is in a final completed state ({statusMeta.label}).</span>
                        </span>
                      )}
                    </>
                  );
                })()}
              </div>
            </div>
          ) : (
            /* Admin Read-Only Fulfillment Status Panel with Eligible Order Cancellation */
            <div className="order-readonly-status-panel mt-4">
              <div className="readonly-status-info">
                <div className="flex items-center gap-2">
                  <span className="readonly-status-title">Fulfillment Status:</span>
                  <OrderStatusBadge status={order.orderStatus || order.status} />
                </div>
                <p className="readonly-status-desc">
                  {ORDER_STATUS_META[order.orderStatus || order.status]?.description}
                </p>
              </div>

              <div className="flex items-center justify-between gap-3 flex-wrap mt-3">
                <div className="readonly-status-role-badge">
                  <ShieldCheck size={14} className="text-primary flex-shrink-0" />
                  <span>Fulfillment managed operationally by Inventory & Kitchen staff</span>
                </div>

                {/* Admin can cancel eligible PENDING_PAYMENT, PLACED, and CONFIRMED orders */}
                {CANCELLABLE_STATUSES.includes(order.orderStatus || order.status) && (
                  <button
                    type="button"
                    className="btn-danger btn-sm"
                    onClick={() => onCancel(order)}
                    disabled={busy}
                  >
                    <XCircle size={15} />
                    <span>Cancel Order</span>
                  </button>
                )}
              </div>
            </div>
          )}
        </div>

        {/* Modal Actions Footer */}
        <div className="modal-actions">
          <button
            type="button"
            onClick={onClose}
            className="btn-secondary"
          >
            Close
          </button>
        </div>
      </div>
    </div>
  );
};
