import { Mail, User, CheckCircle2, Clock, Trash2, Power, PowerOff } from 'lucide-react';
import { isManagerActive } from '../../utils/managers';

/** The staff directory. `onAction(type, manager)` gets 'DEACTIVATE', 'REACTIVATE' or 'DELETE'. */
export const ManagersTable = ({ managers, total, onAction }) => {
  return (
    <div className="table-responsive card inventory-table-card">
      <div className="table-header-strip">
        <span className="table-count-label">
          Showing&nbsp;<strong>{managers.length}</strong>&nbsp;of&nbsp;<strong>{total}</strong>&nbsp;managers
        </span>
      </div>

      <table className="inventory-table admin-managers-table">
        <thead>
          <tr>
            <th style={{ width: '9%' }}>Manager ID</th>
            <th style={{ width: '16%' }}>Username / Name</th>
            <th style={{ width: '25%' }}>Email Address</th>
            <th style={{ width: '16%' }}>Assigned Role</th>
            <th style={{ width: '14%' }}>Account Status</th>
            <th style={{ width: '20%' }}>Actions</th>
          </tr>
        </thead>
        <tbody>
          {managers.map((manager) => {
            const active = isManagerActive(manager);

            return (
              <tr key={manager.id || manager.username} className="inventory-row">
                <td className="font-bold">
                  <span className="table-manager-id">
                    #{manager.id}
                  </span>
                </td>
                <td>
                  <div className="manager-user-cell">
                    <div className="manager-user-avatar">
                      <User size={16} />
                    </div>
                    <span className="manager-username font-semibold">
                      {manager.username || manager.name || 'Inventory Manager'}
                    </span>
                  </div>
                </td>
                <td>
                  <div className="manager-email-cell text-muted">
                    <Mail size={14} className="inline-icon mr-1" />
                    <span>{manager.email || 'N/A'}</span>
                  </div>
                </td>
                <td>
                  <span className="role-pill role-inventory_manager">
                    INVENTORY MANAGER
                  </span>
                </td>
                <td>
                  {active ? (
                    <span className="status-badge badge-delivered">
                      <CheckCircle2 size={12} /> Active
                    </span>
                  ) : (
                    <span className="status-badge badge-cancelled">
                      <Clock size={12} /> Inactive
                    </span>
                  )}
                </td>
                <td>
                  <div className="table-action-group">
                    {active ? (
                      <button
                        onClick={() => onAction('DEACTIVATE', manager)}
                        className="btn-sm btn-warning"
                        style={{ display: 'inline-flex', alignItems: 'center', gap: '0.4rem' }}
                        title="Deactivate account (reversible)"
                      >
                        <PowerOff size={13} />
                        <span>Deactivate</span>
                      </button>
                    ) : (
                      <button
                        onClick={() => onAction('REACTIVATE', manager)}
                        className="btn-sm btn-success"
                        style={{ display: 'inline-flex', alignItems: 'center', gap: '0.4rem' }}
                        title="Reactivate account (reversible)"
                      >
                        <Power size={13} />
                        <span>Reactivate</span>
                      </button>
                    )}

                    <button
                      onClick={() => onAction('DELETE', manager)}
                      className="btn-sm btn-danger"
                      style={{ display: 'inline-flex', alignItems: 'center', gap: '0.4rem' }}
                      title="Permanently delete account from database"
                    >
                      <Trash2 size={13} />
                      <span>Delete</span>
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
