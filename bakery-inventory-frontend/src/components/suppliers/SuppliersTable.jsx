import { Mail, Phone, MapPin, Edit2, CheckCircle2, XCircle } from 'lucide-react';

/** One page of suppliers. `onToggleStatus(supplier, action)` gets 'activate' or 'deactivate'. */
export const SuppliersTable = ({ suppliers, total, onEdit, onToggleStatus }) => {
  return (
    <div className="table-responsive card inventory-table-card">
      <div className="table-header-strip">
        <span className="table-count-label">
          Showing&nbsp;<strong>{suppliers.length}</strong>&nbsp;of&nbsp;<strong>{total}</strong>&nbsp;registered suppliers
        </span>
      </div>

      <table className="inventory-table supplier-table">
        <thead>
          <tr>
            <th style={{ width: '6%' }}>ID</th>
            <th style={{ width: '22%' }}>Supplier / Company</th>
            <th style={{ width: '21%' }}>Contact Email</th>
            <th style={{ width: '14%' }}>Phone</th>
            <th style={{ width: '20%' }}>Address / Warehouse</th>
            <th style={{ width: '8%' }}>Status</th>
            <th style={{ width: '15%' }} className="actions-column-header">
              Actions
            </th>
          </tr>
        </thead>
        <tbody>
          {suppliers.map((sup) => {
            const isActive = sup.isActive !== false;

            return (
              <tr
                key={sup.id}
                className={`inventory-row ${!isActive ? 'row-inactive-supplier' : ''}`}
              >
                {/* ID */}
                <td>
                  <span className="tx-id-badge">#{sup.id}</span>
                </td>

                {/* Supplier Name */}
                <td>
                  <div className="product-cell">
                    <span className="product-cell-name font-bold">
                      {sup.name}
                    </span>
                  </div>
                </td>

                {/* Email */}
                <td>
                  {sup.email ? (
                    <a
                      href={`mailto:${sup.email}`}
                      className="supplier-contact-link"
                      title="Send email"
                    >
                      <Mail size={13} />
                      <span>{sup.email}</span>
                    </a>
                  ) : (
                    <span className="text-muted">—</span>
                  )}
                </td>

                {/* Phone */}
                <td>
                  {sup.phone ? (
                    <a
                      href={`tel:${sup.phone}`}
                      className="supplier-phone-link"
                      title="Call supplier"
                    >
                      <Phone size={13} />
                      <span>{sup.phone}</span>
                    </a>
                  ) : (
                    <span className="text-muted">—</span>
                  )}
                </td>

                {/* Address */}
                <td>
                  {sup.address ? (
                    <div className="supplier-address-cell">
                      <MapPin size={13} className="text-muted" style={{ flexShrink: 0, marginTop: '3px' }} />
                      <span>{sup.address}</span>
                    </div>
                  ) : (
                    <span className="text-muted">—</span>
                  )}
                </td>

                {/* Status Badge */}
                <td>
                  <span
                    className={`stock-badge-table ${
                      isActive ? 'badge-optimal' : 'badge-out'
                    }`}
                  >
                    {isActive ? (
                      <>
                        <CheckCircle2 size={13} /> Active
                      </>
                    ) : (
                      <>
                        <XCircle size={13} /> Inactive
                      </>
                    )}
                  </span>
                </td>

                {/* Actions */}
                <td className="actions-cell">
                  <div className="action-buttons-group">
                    <button
                      onClick={() => onEdit(sup)}
                      className="btn-sm btn-secondary btn-supplier-edit"
                      title="Edit supplier details"
                    >
                      <Edit2 size={12} style={{ marginRight: '4px' }} /> Edit
                    </button>

                    {isActive ? (
                      <button
                        onClick={() => onToggleStatus(sup, 'deactivate')}
                        className="btn-sm btn-danger btn-supplier-toggle"
                        title="Deactivate supplier"
                      >
                        Deactivate
                      </button>
                    ) : (
                      <button
                        onClick={() => onToggleStatus(sup, 'activate')}
                        className="btn-sm btn-success btn-supplier-toggle"
                        title="Activate supplier"
                      >
                        Activate
                      </button>
                    )}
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
