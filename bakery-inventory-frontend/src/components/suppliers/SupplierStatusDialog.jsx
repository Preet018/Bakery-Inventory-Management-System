import { X, CheckCircle2, XCircle } from 'lucide-react';

/** Asks before a supplier is activated or deactivated (`action`). */
export const SupplierStatusDialog = ({ supplier, action, submitting, onConfirm, onClose }) => {
  return (
    <div className="modal-overlay" onClick={onClose}>
      <div
        className="modal-container card confirmation-modal"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="modal-header">
          <div className="modal-header-icon-title">
            {action === 'deactivate' ? (
              <XCircle className="text-danger" size={22} />
            ) : (
              <CheckCircle2 className="text-success" size={22} />
            )}
            <h3>
              {action === 'deactivate'
                ? 'Deactivate Supplier?'
                : 'Activate Supplier?'}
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
          <p>
            {action === 'deactivate' ? (
              <>
                Are you sure you want to deactivate{' '}
                <strong>{supplier.name}</strong>?
                Deactivated suppliers will be marked as inactive in the directory.
              </>
            ) : (
              <>
                Are you sure you want to activate{' '}
                <strong>{supplier.name}</strong>?
                Active suppliers are available for stock purchasing and procurement.
              </>
            )}
          </p>
        </div>

        <div className="modal-actions">
          <button
            type="button"
            onClick={onClose}
            className="btn-secondary"
            disabled={submitting}
          >
            Cancel
          </button>
          <button
            type="button"
            onClick={onConfirm}
            className={
              action === 'deactivate'
                ? 'btn-danger'
                : 'btn-success'
            }
            disabled={submitting}
          >
            {submitting
              ? 'Processing...'
              : action === 'deactivate'
              ? 'Yes, Deactivate'
              : 'Yes, Activate'}
          </button>
        </div>
      </div>
    </div>
  );
};
