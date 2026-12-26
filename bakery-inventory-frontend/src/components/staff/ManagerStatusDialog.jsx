import { useState } from 'react';
import { Power, PowerOff } from 'lucide-react';
import { ManagerDialog } from './ManagerDialog';
import { adminService } from '../../services/adminService';
import { getErrorMessage } from '../../utils/apiError';

/** Asks before a manager account is deactivated (`deactivate`) or reactivated. Both can be undone. */
export const ManagerStatusDialog = ({ manager, deactivate, onClose, onDone }) => {
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState(null);

  const handleClose = () => {
    if (!submitting) onClose();
  };

  const handleConfirm = async () => {
    setSubmitting(true);
    setError(null);

    try {
      if (deactivate) {
        await adminService.deactivateInventoryManager(manager.id);
      } else {
        await adminService.reactivateInventoryManager(manager.id);
      }
      onDone(`Inventory Manager "${manager.username}" was ${deactivate ? 'deactivated' : 'reactivated'} successfully.`);
    } catch (err) {
      const action = deactivate ? 'deactivate' : 'reactivate';
      console.error(`Failed to ${action} manager:`, err);
      setError(getErrorMessage(err, `Action failed: Could not ${action} the manager.`));
      setSubmitting(false);
    }
  };

  return (
    <ManagerDialog
      icon={
        deactivate ? (
          <div className="header-icon-box icon-amber">
            <PowerOff className="text-amber" size={20} />
          </div>
        ) : (
          <div className="header-icon-box icon-green">
            <Power className="text-success" size={20} />
          </div>
        )
      }
      title={deactivate ? 'Deactivate Inventory Manager' : 'Reactivate Inventory Manager'}
      subtitle={
        deactivate
          ? 'Suspend manager access to inventory operations'
          : 'Restore manager access to inventory operations'
      }
      error={error}
      submitting={submitting}
      onClose={handleClose}
    >
      <div className="mb-2" style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', flexWrap: 'wrap' }}>
        <span style={{ color: '#4B5563' }}>
          Are you sure you want to {deactivate ? 'deactivate' : 'reactivate'} manager:
        </span>
        <strong style={{ color: '#451A03', fontSize: '1.02rem' }}>{manager.username}</strong>
        <span style={{ fontSize: '0.75rem', fontWeight: '700', padding: '2px 7px', borderRadius: '9999px', background: '#FEF3C7', color: '#B45309', border: '1px solid #FDE68A' }}>
          #{manager.id}
        </span>
      </div>
      <p className="text-muted text-sm mb-3">
        <strong>Reversible:</strong>{' '}
        {deactivate
          ? 'This manager will be marked inactive and unable to access inventory management operations. Their email address and account records are preserved, and you can reactivate this account at any time.'
          : 'The manager will be restored to active status and will regain full access to inventory and stock operations.'}
      </p>

      <div className="modal-actions">
        <button type="button" onClick={handleClose} disabled={submitting} className="btn-secondary">
          Cancel
        </button>
        <button
          type="button"
          onClick={handleConfirm}
          disabled={submitting}
          className={deactivate ? 'btn-danger' : 'btn-success'}
        >
          {deactivate
            ? submitting ? 'Deactivating...' : 'Confirm Deactivation'
            : submitting ? 'Reactivating...' : 'Confirm Reactivation'}
        </button>
      </div>
    </ManagerDialog>
  );
};
