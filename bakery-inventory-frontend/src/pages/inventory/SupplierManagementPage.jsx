import React, { useEffect, useState, useRef } from 'react';
import { supplierService } from '../../services/supplierService';
import { BackOfficeHeaderBadge } from '../../components/common/BackOfficeHeaderBadge';
import Pagination from '../../components/common/Pagination';
import { SupplierFormModal } from '../../components/suppliers/SupplierFormModal';
import { SupplierStatusDialog } from '../../components/suppliers/SupplierStatusDialog';
import { SuppliersTable } from '../../components/suppliers/SuppliersTable';
import { pageContent, pageMeta } from '../../utils/paging';
import { getErrorMessage } from '../../utils/apiError';
import {
  Truck,
  Plus,
  RefreshCw,
  X,
  ArrowLeft,
  CheckCircle2,
  XCircle,
  Search,
  AlertCircle,
  Building,
} from 'lucide-react';
import { Link } from 'react-router-dom';
import { useDelayedSearch } from '../../hooks/useDelayedSearch';

// Backend "active" filter for each status tab; ALL sends none.
const STATUS_FILTER_ACTIVE = { ALL: undefined, ACTIVE: true, INACTIVE: false };

export const SupplierManagementPage = () => {
  const [suppliers, setSuppliers] = useState([]);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [statusFilter, setStatusFilterState] = useState('ALL'); // ALL | ACTIVE | INACTIVE

  // Suppliers arrive one page at a time; the backend applies the search and status filter.
  const [page, setPage] = useState(0);
  const [pageInfo, setPageInfo] = useState({ totalPages: 0, totalElements: 0 });
  const [counts, setCounts] = useState({ total: 0, active: 0 });
  const latestRequest = useRef(0);
  const hasLoaded = useRef(false);

  // Changing the status filter starts again from the first page.
  const setStatusFilter = (value) => {
    setStatusFilterState(value);
    setPage(0);
  };

  const { searchText: searchTerm, setSearchText: setSearchTerm, appliedSearch } = useDelayedSearch(setPage);

  // Supplier form: { supplier } when open, with no supplier to add one
  const [supplierForm, setSupplierForm] = useState(null);

  // Deactivate/Activate Confirmation Dialog
  const [confirmDialog, setConfirmDialog] = useState(null); // { supplier, action: 'activate' | 'deactivate' }

  const [submitting, setSubmitting] = useState(false);
  const [pageError, setPageError] = useState(null);
  const [successBanner, setSuccessBanner] = useState(null);
  const [lastUpdated, setLastUpdated] = useState(null);

  // Fetch the current page of suppliers and the active / total counts for the KPI cards
  const fetchSuppliers = async (isManualRefresh = false) => {
    const requestId = ++latestRequest.current;
    try {
      if (isManualRefresh) {
        setRefreshing(true);
      } else if (!hasLoaded.current) {
        setLoading(true);
      }
      setPageError(null);
      const [data, allData, activeData] = await Promise.all([
        supplierService.searchSuppliers({
          page,
          size: 20,
          sort: 'id',
          q: appliedSearch,
          active: STATUS_FILTER_ACTIVE[statusFilter],
        }),
        supplierService.searchSuppliers({ page: 0, size: 1 }),
        supplierService.searchSuppliers({ page: 0, size: 1, active: true }),
      ]);
      if (requestId !== latestRequest.current) return;

      setSuppliers(pageContent(data));
      setPageInfo(pageMeta(data));
      setCounts({ total: pageMeta(allData).totalElements, active: pageMeta(activeData).totalElements });
      hasLoaded.current = true;
      setLastUpdated(new Date());
    } catch (err) {
      if (requestId !== latestRequest.current) return;
      console.error('Failed to load suppliers:', err);
      setPageError(getErrorMessage(err, 'Unable to load supplier records from the server.'));
    } finally {
      if (requestId === latestRequest.current) {
        setLoading(false);
        setRefreshing(false);
      }
    }
  };

  useEffect(() => {
    fetchSuppliers();
  }, [page, appliedSearch, statusFilter]);

  // Summary Metrics (all suppliers, counted by the backend)
  const totalCount = counts.total;
  const activeCount = counts.active;
  const inactiveCount = Math.max(0, counts.total - counts.active);

  // The current page, already searched and filtered by the backend
  const filteredSuppliers = suppliers;

  const handleResetFilters = () => {
    setSearchTerm('');
    setStatusFilter('ALL');
  };

  const handleOpenAddModal = () => setSupplierForm({ supplier: null });

  const handleSaved = (message) => {
    setSuccessBanner(message);
    setSupplierForm(null);
    fetchSuppliers();

    // Auto-hide success banner after 5s
    setTimeout(() => setSuccessBanner(null), 5000);
  };

  // Trigger Activate / Deactivate
  const handleToggleStatus = async () => {
    if (!confirmDialog) return;
    const { supplier, action } = confirmDialog;
    setSubmitting(true);
    setPageError(null);

    try {
      if (action === 'activate') {
        await supplierService.activateSupplier(supplier.id);
        setSuccessBanner(`Supplier "${supplier.name}" has been activated.`);
      } else {
        await supplierService.deactivateSupplier(supplier.id);
        setSuccessBanner(`Supplier "${supplier.name}" has been deactivated.`);
      }

      setConfirmDialog(null);
      fetchSuppliers();
      setTimeout(() => setSuccessBanner(null), 5000);
    } catch (err) {
      console.error('Status toggle error:', err);
      setConfirmDialog(null);
      setPageError(getErrorMessage(err, 'Failed to update supplier status.'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="supplier-page page-container">
      {/* Sub-Page Back Navigation */}
      <Link to="/inventory/manage" className="back-link">
        <ArrowLeft size={16} /> Back to Manage Inventory
      </Link>

      {/* Page Header */}
      <div className="dashboard-header-container">
        <div className="dashboard-title-area">
          <BackOfficeHeaderBadge lastUpdated={lastUpdated} />
          <h1>Supplier Management</h1>
          <p className="dashboard-subtitle">
            Manage ingredient vendors, bulk suppliers, contact records, and active procurement listings
          </p>
        </div>

        <div className="dashboard-header-actions">
          <button
            onClick={() => fetchSuppliers(true)}
            className="btn-secondary refresh-btn"
            disabled={refreshing || loading}
            title="Refresh supplier list"
          >
            <RefreshCw className={refreshing ? 'spinner' : ''} size={16} />
            <span>{refreshing ? 'Refreshing...' : 'Refresh'}</span>
          </button>

          <button onClick={handleOpenAddModal} className="btn-primary">
            <Plus size={16} /> Add Supplier
          </button>
        </div>
      </div>

      {/* Page Error Banner */}
      {pageError && (
        <div className="alert alert-danger mb-4" style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
          <div className="flex items-center gap-2">
            <AlertCircle size={18} className="text-danger" />
            <span>{pageError}</span>
          </div>
          <button
            onClick={() => setPageError(null)}
            className="banner-close-btn"
            aria-label="Dismiss error"
          >
            <X size={14} />
          </button>
        </div>
      )}

      {/* Success Notification Banner */}
      {successBanner && (
        <div className="supplier-success-banner">
          <div className="flex items-center gap-2">
            <CheckCircle2 size={18} className="text-success" />
            <span>{successBanner}</span>
          </div>
          <button
            onClick={() => setSuccessBanner(null)}
            className="banner-close-btn"
            aria-label="Dismiss banner"
          >
            <X size={14} />
          </button>
        </div>
      )}

      {/* Summary KPI Cards */}
      <div className="metrics-grid supplier-metrics-grid">
        {/* Total Suppliers */}
        <div
          className={`metric-card card ${statusFilter === 'ALL' ? 'active-metric metric-card-all' : ''}`}
          onClick={() => setStatusFilter('ALL')}
          role="button"
          tabIndex={0}
        >
          <div className="metric-icon-wrapper icon-blue">
            <Building size={24} />
          </div>
          <div className="metric-info">
            <div className="metric-value">{totalCount}</div>
            <div className="metric-label">Total Registered Suppliers</div>
            <div className="metric-subtext">Active and archived vendors</div>
          </div>
        </div>

        {/* Active Suppliers */}
        <div
          className={`metric-card card ${statusFilter === 'ACTIVE' ? 'active-metric metric-card-optimal' : ''}`}
          onClick={() => setStatusFilter(statusFilter === 'ACTIVE' ? 'ALL' : 'ACTIVE')}
          role="button"
          tabIndex={0}
        >
          <div className="metric-icon-wrapper icon-green">
            <CheckCircle2 size={24} />
          </div>
          <div className="metric-info">
            <div className="metric-value">{activeCount}</div>
            <div className="metric-label">Active Suppliers</div>
            <div className="metric-subtext">Available for purchasing</div>
          </div>
        </div>

        {/* Inactive Suppliers */}
        <div
          className={`metric-card card ${statusFilter === 'INACTIVE' ? 'active-metric metric-card-out' : ''}`}
          onClick={() => setStatusFilter(statusFilter === 'INACTIVE' ? 'ALL' : 'INACTIVE')}
          role="button"
          tabIndex={0}
        >
          <div className="metric-icon-wrapper icon-red">
            <XCircle size={24} />
          </div>
          <div className="metric-info">
            <div className="metric-value">{inactiveCount}</div>
            <div className="metric-label">Inactive Suppliers</div>
            <div className="metric-subtext">Procurement paused</div>
          </div>
        </div>
      </div>

      {/* Search Toolbar */}
      <div className="inventory-toolbar card">
        <div className="toolbar-search-wrapper" style={{ width: '100%' }}>
          <Search size={16} className="search-icon" />
          <input
            type="text"
            placeholder="Search by supplier name, email, phone, or location..."
            value={searchTerm}
            onChange={(e) => setSearchTerm(e.target.value)}
            className="search-field"
            id="supplier-search-input"
            aria-label="Search suppliers"
            autoComplete="off"
            autoCorrect="off"
            spellCheck="false"
          />
          {searchTerm && (
            <button
              onClick={() => setSearchTerm('')}
              className="clear-search-btn"
              aria-label="Clear search"
            >
              <X size={14} />
            </button>
          )}
        </div>
      </div>

      {/* Supplier Data Table & List */}
      {loading ? (
        <div className="loading-state card">
          <RefreshCw className="spinner" size={36} />
          <p>Loading supplier directory...</p>
        </div>
      ) : totalCount === 0 ? (
        <div className="empty-state card">
          <Truck size={48} className="text-muted" />
          <h3>No Suppliers Found</h3>
          <p>Register your flour, dairy, and packaging vendors to start recording purchase orders.</p>
          <button onClick={handleOpenAddModal} className="btn-primary mt-3">
            <Plus size={16} /> Add First Supplier
          </button>
        </div>
      ) : filteredSuppliers.length === 0 ? (
        <div className="empty-state card">
          <Truck size={48} className="text-muted" />
          <h3>No matching suppliers found</h3>
          <p>No vendors matched your current filter and search criteria.</p>
          <button onClick={handleResetFilters} className="btn-secondary mt-3">
            Clear All Filters
          </button>
        </div>
      ) : (
        <>
          <SuppliersTable
            suppliers={filteredSuppliers}
            total={pageInfo.totalElements}
            onEdit={(supplier) => setSupplierForm({ supplier })}
            onToggleStatus={(supplier, action) => setConfirmDialog({ supplier, action })}
          />
          <Pagination page={page} totalPages={pageInfo.totalPages} onPageChange={setPage} />
        </>
      )}

      {/* Dialogs */}
      {supplierForm && (
        <SupplierFormModal
          supplier={supplierForm.supplier}
          onClose={() => setSupplierForm(null)}
          onSaveStart={() => setPageError(null)}
          onSaved={handleSaved}
        />
      )}

      {confirmDialog && (
        <SupplierStatusDialog
          supplier={confirmDialog.supplier}
          action={confirmDialog.action}
          submitting={submitting}
          onConfirm={handleToggleStatus}
          onClose={() => setConfirmDialog(null)}
        />
      )}
    </div>
  );
};
