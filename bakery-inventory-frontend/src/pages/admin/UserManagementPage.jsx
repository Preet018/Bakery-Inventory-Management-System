import React, { useEffect, useState, useMemo } from 'react';
import { adminService } from '../../services/adminService';
import { BackOfficeHeaderBadge } from '../../components/common/BackOfficeHeaderBadge';
import { ManagerDeleteDialog } from '../../components/staff/ManagerDeleteDialog';
import { ManagerStatusDialog } from '../../components/staff/ManagerStatusDialog';
import { ManagersTable } from '../../components/staff/ManagersTable';
import { RegisterManagerModal } from '../../components/staff/RegisterManagerModal';
import { getErrorMessage } from '../../utils/apiError';
import { isManagerActive } from '../../utils/managers';
import {
  Users,
  UserCheck,
  UserX,
  UserPlus,
  RefreshCw,
  Search,
  X,
  CheckCircle2,
  AlertCircle,
} from 'lucide-react';

const EMPTY_REGISTRATION = { username: '', email: '', password: '' };

/**
 * UserManagementPage Component
 * Complete Admin User Management for Inventory Manager accounts.
 *
 * Backed exclusively by backend database endpoints (no localStorage fallbacks):
 * - KPI Metrics: Total, Active, Inactive Inventory Managers.
 * - Live directory search by ID (#1 or 1), username, and email.
 * - Reversible account status toggling (Deactivate / Reactivate) preserving all account details.
 * - Permanent account deletion with safe database record handling.
 * - Register New Manager modal reusing standard backend registration logic.
 */
export const UserManagementPage = () => {
  const [managers, setManagers] = useState([]);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [lastUpdated, setLastUpdated] = useState(null);
  const [error, setError] = useState(null);
  const [successMsg, setSuccessMsg] = useState(null);

  // Search & KPI Filter State
  const [searchQuery, setSearchQuery] = useState('');
  const [filterMode, setFilterMode] = useState('ALL'); // 'ALL' | 'ACTIVE' | 'INACTIVE'

  // The open account dialog: { type: 'DEACTIVATE' | 'REACTIVATE' | 'DELETE', manager }
  const [managerAction, setManagerAction] = useState(null);

  // Registration dialog; what was typed stays until the account is created
  const [showRegisterModal, setShowRegisterModal] = useState(false);
  const [regForm, setRegForm] = useState(EMPTY_REGISTRATION);

  const fetchManagers = async (isManual = false) => {
    try {
      if (isManual) {
        setRefreshing(true);
      } else {
        setLoading(true);
      }
      setError(null);

      const data = await adminService.getInventoryManagers();
      setManagers(Array.isArray(data) ? data : []);
      setLastUpdated(new Date());
    } catch (err) {
      console.error('Failed to load Inventory Managers:', err);
      setError(getErrorMessage(err, 'Unable to load inventory managers from the backend database.'));
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  };

  useEffect(() => {
    fetchManagers();
  }, []);

  // Auto-dismiss success message after 6 seconds
  useEffect(() => {
    if (successMsg) {
      const timer = setTimeout(() => {
        setSuccessMsg(null);
      }, 6000);
      return () => clearTimeout(timer);
    }
  }, [successMsg]);

  // Summary Metrics (Backend-backed source of truth)
  const totalManagers = managers.length;
  const activeManagers = managers.filter((m) => isManagerActive(m)).length;
  const inactiveManagers = managers.filter((m) => !isManagerActive(m)).length;

  // Contextual Frontend Filtering against data loaded from backend
  const filteredManagers = useMemo(() => {
    return managers.filter((manager) => {
      const active = isManagerActive(manager);

      // 1. KPI Card Status Filter
      if (filterMode === 'ACTIVE' && !active) return false;
      if (filterMode === 'INACTIVE' && active) return false;

      // 2. Search Query (supports partial ID like #1 or 1, and username matching)
      if (searchQuery.trim()) {
        const q = searchQuery.trim().toLowerCase();
        const rawId = q.replace(/^#\s*/, '');

        const idMatch =
          String(manager.id || '') === rawId ||
          `#${manager.id}`.toLowerCase().includes(q) ||
          (rawId && String(manager.id || '').includes(rawId));
        const usernameMatch = (manager.username || '').toLowerCase().includes(q);
        const nameMatch = (manager.name || '').toLowerCase().includes(q);

        if (!idMatch && !usernameMatch && !nameMatch) {
          return false;
        }
      }

      return true;
    });
  }, [managers, filterMode, searchQuery]);

  const handleManagerActionDone = (message) => {
    setSuccessMsg(message);
    setManagerAction(null);
    fetchManagers(false);
  };

  const handleRegistered = (message) => {
    setSuccessMsg(message);
    setShowRegisterModal(false);
    setRegForm(EMPTY_REGISTRATION);
    fetchManagers(false);
  };

  return (
    <div className="admin-dashboard-page user-admin-page page-container">
      {/* ===================================================
          1. HEADER & ACTIONS
          =================================================== */}
      <div className="dashboard-header-container">
        <div className="dashboard-title-area">
          <BackOfficeHeaderBadge lastUpdated={lastUpdated} />
          <h1>User Account Administration</h1>
          <p className="dashboard-subtitle">
            Manage registered Inventory Manager accounts, authorizations, and credentials
          </p>
        </div>

        <div className="dashboard-header-actions">
          <button
            onClick={() => fetchManagers(true)}
            className="btn-secondary refresh-btn"
            disabled={refreshing || loading}
            title="Refresh manager directory from database"
          >
            <RefreshCw className={refreshing ? 'spinner' : ''} size={16} />
            <span>{refreshing ? 'Refreshing...' : 'Refresh'}</span>
          </button>

          <button
            onClick={() => setShowRegisterModal(true)}
            className="btn-primary"
            title="Register new Inventory Manager"
          >
            <UserPlus size={16} />
            <span>Register New Manager</span>
          </button>
        </div>
      </div>

      {/* Global Error Banner */}
      {error && (
        <div className="error-alert mb-4">
          <AlertCircle size={18} />
          <span>{error}</span>
        </div>
      )}

      {/* Global Success Banner */}
      {successMsg && (
        <div className="success-alert mb-4 flex-between">
          <div className="flex-center gap-2">
            <CheckCircle2 size={18} />
            <span>{successMsg}</span>
          </div>
          <button
            onClick={() => setSuccessMsg(null)}
            className="modal-close-btn"
            aria-label="Dismiss message"
          >
            <X size={14} />
          </button>
        </div>
      )}

      {/* ===================================================
          2. INVENTORY MANAGER 3 KPI CARDS
          =================================================== */}
      <div className="metrics-grid admin-staff-metrics-grid mb-6">
        {/* Total Inventory Managers */}
        <div
          className={`metric-card card ${filterMode === 'ALL' ? 'active-metric metric-card-all' : ''}`}
          onClick={() => setFilterMode('ALL')}
          role="button"
          tabIndex={0}
        >
          <div className="metric-icon-wrapper icon-blue">
            <Users size={24} />
          </div>
          <div className="metric-info">
            <div className="metric-value">{totalManagers}</div>
            <div className="metric-label">Total Inventory Managers</div>
            <div className="metric-subtext">All registered manager accounts</div>
          </div>
        </div>

        {/* Active Inventory Managers */}
        <div
          className={`metric-card card ${filterMode === 'ACTIVE' ? 'active-metric metric-card-optimal' : ''}`}
          onClick={() => setFilterMode(filterMode === 'ACTIVE' ? 'ALL' : 'ACTIVE')}
          role="button"
          tabIndex={0}
        >
          <div className="metric-icon-wrapper icon-green">
            <UserCheck size={24} />
          </div>
          <div className="metric-info">
            <div className="metric-value">{activeManagers}</div>
            <div className="metric-label">Active Inventory Managers</div>
            <div className="metric-subtext">Authorized for stock operations</div>
          </div>
        </div>

        {/* Inactive Inventory Managers */}
        <div
          className={`metric-card card ${filterMode === 'INACTIVE' ? 'active-metric metric-card-out' : ''}`}
          onClick={() => setFilterMode(filterMode === 'INACTIVE' ? 'ALL' : 'INACTIVE')}
          role="button"
          tabIndex={0}
        >
          <div className="metric-icon-wrapper icon-red">
            <UserX size={24} />
          </div>
          <div className="metric-info">
            <div className="metric-value">{inactiveManagers}</div>
            <div className="metric-label">Inactive Inventory Managers</div>
            <div className="metric-subtext">Deactivated or pending verification</div>
          </div>
        </div>
      </div>

      {/* ===================================================
          3. SEARCH TOOLBAR
          =================================================== */}
      <div className="inventory-toolbar card mb-6">
        <div className="toolbar-search-wrapper" style={{ width: '100%' }}>
          <Search size={16} className="search-icon" />
          <input
            type="text"
            placeholder="Search by Manager ID (#1) or username..."
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            className="search-field"
            aria-label="Search inventory managers"
            autoComplete="off"
            autoCorrect="off"
            spellCheck="false"
          />
          {searchQuery && (
            <button
              onClick={() => setSearchQuery('')}
              className="clear-search-btn"
              aria-label="Clear search"
            >
              <X size={14} />
            </button>
          )}
        </div>
      </div>

      {/* ===================================================
          4. INVENTORY MANAGERS DIRECTORY TABLE
          =================================================== */}
      <div className="admin-section">
        <div className="section-header-row flex-between mb-3">
          <div>
            <h2 className="section-title">Inventory Manager Directory</h2>
            <p className="section-subtitle">
              Manage lifecycle, access activation, and credentials of staff members
            </p>
          </div>
        </div>

        {loading ? (
          <div className="loading-state admin-table-container admin-empty-container card">
            <RefreshCw className="spinner" size={28} />
            <p className="mt-2 text-muted">Loading inventory managers from database...</p>
          </div>
        ) : totalManagers === 0 ? (
          <div className="empty-state card text-center py-8">
            <div className="empty-icon-circle mb-3" style={{ margin: '0 auto' }}>
              <Users size={36} className="text-muted" />
            </div>
            <h3>No Inventory Managers Registered</h3>
            <p className="text-muted mb-3">No inventory manager accounts have been created yet.</p>
            <button
              onClick={() => {
                setRegForm(EMPTY_REGISTRATION);
                setShowRegisterModal(true);
              }}
              className="btn-primary mt-2"
              style={{ margin: '0 auto' }}
            >
              <UserPlus size={16} />
              <span>Register First Manager</span>
            </button>
          </div>
        ) : filteredManagers.length === 0 ? (
          <div className="admin-table-container">
            <div className="table-header-strip">
              <span className="table-count-label">
                Showing&nbsp;<strong>0</strong>&nbsp;of&nbsp;<strong>{totalManagers}</strong>&nbsp;managers
              </span>
            </div>
            <div className="empty-state admin-empty-container card" style={{ minHeight: '232px' }}>
              <Users size={40} className="text-muted mb-2" />
              <h3>No Matching Managers Found</h3>
              <p className="text-muted mb-3">
                {searchQuery.trim()
                  ? `No managers match your current search query "${searchQuery.trim()}".`
                  : 'No inventory managers found for the selected filter.'}
              </p>
              {searchQuery && (
                <button onClick={() => setSearchQuery('')} className="btn-secondary" style={{ margin: '0 auto' }}>
                  <X size={14} /> Clear Search
                </button>
              )}
            </div>
          </div>
        ) : (          <ManagersTable
            managers={filteredManagers}
            total={totalManagers}
            onAction={(type, manager) => setManagerAction({ type, manager })}
          />
        )}
      </div>

      {/* ===================================================
          5. DIALOGS
          =================================================== */}
      {managerAction?.type === 'DELETE' && (
        <ManagerDeleteDialog
          manager={managerAction.manager}
          onClose={() => setManagerAction(null)}
          onDone={handleManagerActionDone}
        />
      )}

      {managerAction && managerAction.type !== 'DELETE' && (
        <ManagerStatusDialog
          manager={managerAction.manager}
          deactivate={managerAction.type === 'DEACTIVATE'}
          onClose={() => setManagerAction(null)}
          onDone={handleManagerActionDone}
        />
      )}

      {showRegisterModal && (
        <RegisterManagerModal
          form={regForm}
          onFormChange={setRegForm}
          onClose={() => setShowRegisterModal(false)}
          onRegistered={handleRegistered}
        />
      )}
    </div>
  );
};
