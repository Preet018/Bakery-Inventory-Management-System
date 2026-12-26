import { X, AlertCircle } from 'lucide-react';

/** The frame of the dialogs that act on one manager: heading, error message and body. */
export const ManagerDialog = ({ icon, title, subtitle, error, submitting, onClose, children }) => {
  return (
    <div className="modal-overlay" onClick={onClose}>
      <div
        className="modal-container card confirmation-modal backoffice-modal"
        onClick={(e) => e.stopPropagation()}
        style={{ maxWidth: '540px' }}
      >
        <div className="modal-header">
          <div className="modal-header-icon-title">
            {icon}
            <div>
              <h3 style={{ margin: 0, fontSize: '1.15rem' }}>{title}</h3>
              <div className="modal-subtitle" style={{ fontSize: '0.8rem', color: 'var(--color-text-muted)', marginTop: '2px' }}>
                {subtitle}
              </div>
            </div>
          </div>
          <button
            onClick={onClose}
            disabled={submitting}
            className="modal-close-btn"
            aria-label="Close dialog"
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

        <div className="confirmation-modal-body">{children}</div>
      </div>
    </div>
  );
};
