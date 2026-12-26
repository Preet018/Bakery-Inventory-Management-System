import { RefreshCw, X, AlertTriangle } from 'lucide-react';

/** Asks before a product is hidden from, or put back in, the storefront. */
export const ProductStatusDialog = ({ product, submitting, onConfirm, onClose }) => {
  return (
    <div
      className="modal-overlay"
      onClick={() => !submitting && onClose()}
    >
      <div
        className="modal-container card confirmation-modal backoffice-modal"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="modal-header">
          <div className="modal-header-icon-title">
            <div
              className={`header-icon-box ${
                product.isActive ? 'icon-amber' : 'icon-green'
              }`}
            >
              <AlertTriangle
                size={20}
                className={product.isActive ? 'text-amber' : 'text-success'}
              />
            </div>
            <div>
              <h3>
                {product.isActive ? 'Deactivate Product' : 'Reactivate Product'}
              </h3>
              <div className="modal-subtitle">
                {product.isActive
                  ? 'Hide product from customer storefront'
                  : 'Restore product visibility to storefront'}
              </div>
            </div>
          </div>
          <button
            type="button"
            className="modal-close-btn"
            onClick={onClose}
            disabled={submitting}
            aria-label="Close modal"
          >
            <X size={18} />
          </button>
        </div>
        <div className="confirmation-modal-body py-2">
          {product.isActive ? (
            <p>
              Are you sure you want to deactivate <strong>"{product.name}"</strong>?
              Deactivated products and their gallery images will be hidden from the customer storefront catalog.
            </p>
          ) : (
            <p>
              Are you sure you want to reactivate <strong>"{product.name}"</strong>?
              This product and its active gallery images will immediately become visible to customers.
            </p>
          )}
        </div>
        <div className="modal-actions flex-end gap-2 mt-4 pt-3 border-top">
          <button
            type="button"
            className="btn-secondary"
            onClick={onClose}
            disabled={submitting}
          >
            Cancel
          </button>
          <button
            type="button"
            className={product.isActive ? 'btn-danger' : 'btn-success'}
            onClick={onConfirm}
            disabled={submitting}
          >
            {submitting ? (
              <>
                <RefreshCw size={15} className="spinner" />
                <span>Processing...</span>
              </>
            ) : product.isActive ? (
              'Confirm Deactivation'
            ) : (
              'Confirm Reactivation'
            )}
          </button>
        </div>
      </div>
    </div>
  );
};
