import { X, CheckCircle2, XCircle, AlertCircle } from 'lucide-react';
import { ORDER_STATUS_META } from './orderStatus';

/**
 * Asks before an order is cancelled or moved on. `request` is
 * { order, action: 'STATUS_UPDATE' | 'CANCEL', targetStatus?, label }.
 */
export const OrderActionDialog = ({ request, error, busy, onConfirm, onClose }) => {
  return (
    <div className="modal-overlay" onClick={onClose}>
      <div
        className="modal-container card confirmation-modal"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="modal-header">
          <div className="modal-header-icon-title">
            {request.action === 'CANCEL' ? (
              <XCircle className="text-danger" size={22} />
            ) : (
              <CheckCircle2 className="text-primary" size={22} />
            )}
            <h3>
              {request.action === 'CANCEL'
                ? 'Cancel Customer Order?'
                : `Advance Order to ${ORDER_STATUS_META[request.targetStatus]?.label || request.targetStatus}?`}
            </h3>
          </div>
          <button
            onClick={onClose}
            className="modal-close-btn"
            aria-label="Close dialog"
          >
            <X size={20} />
          </button>
        </div>

        <div className="confirmation-modal-body">
          {/* Surface actual safe backend error message inside confirmation modal */}
          {error && (
            <div className="error-alert mb-3">
              <AlertCircle size={18} />
              <span>{error}</span>
            </div>
          )}

          {request.action === 'CANCEL' ? (
            <div className="cancellation-consequences-box">
              <p className="mb-2">
                Are you sure you want to cancel <strong>Order #{request.order?.id}</strong>?
              </p>
              <ul className="text-sm text-muted" style={{ paddingLeft: '1.25rem', lineHeight: '1.6', margin: '0.5rem 0' }}>
                <li>This order will be permanently marked as <strong>Cancelled</strong>.</li>
                <li>All reserved bakery items will be automatically released back to available inventory.</li>
                {request.order?.payment?.paymentStatus === 'PAID' && (
                  <li className="font-semibold text-primary">
                    A full refund of ₹{Number(request.order?.totalAmount || 0).toFixed(2)} will be initiated via Razorpay to the customer's payment method.
                  </li>
                )}
              </ul>
            </div>
          ) : (
            <p>
              Are you sure you want to change the status of <strong>Order #{request.order?.id}</strong> from{' '}
              <strong>{ORDER_STATUS_META[request.order?.orderStatus || request.order?.status]?.label}</strong> to{' '}
              <strong>{ORDER_STATUS_META[request.targetStatus]?.label}</strong>?
            </p>
          )}
        </div>

        <div className="modal-actions">
          <button
            type="button"
            onClick={onClose}
            className="btn-secondary"
            disabled={busy}
          >
            Cancel
          </button>
          <button
            type="button"
            onClick={onConfirm}
            className={request.action === 'CANCEL' ? 'btn-danger' : 'btn-primary'}
            disabled={busy}
          >
            {busy
              ? 'Updating...'
              : request.action === 'CANCEL'
              ? 'Yes, Cancel Order'
              : `Yes, ${request.label || 'Update'}`}
          </button>
        </div>
      </div>
    </div>
  );
};
