import React, { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  AlertCircle,
  AlertTriangle,
  ArrowLeft,
  CalendarClock,
  CheckCircle2,
  Package,
  RefreshCw,
  Search,
  X,
  XCircle,
} from 'lucide-react';
import { inventoryService } from '../../services/inventoryService';
import Pagination from '../../components/common/Pagination';
import { BackOfficeHeaderBadge } from '../../components/common/BackOfficeHeaderBadge';
import { CustomSelect } from '../../components/common/CustomSelect';
import { useDelayedSearch } from '../../hooks/useDelayedSearch';
import { getErrorMessage } from '../../utils/apiError';
import { pageContent, pageMeta } from '../../utils/paging';

const EXPIRY_FILTERS = [
  { value: 3, label: 'Expiring within 3 days' },
  { value: 7, label: 'Expiring within 7 days' },
  { value: 30, label: 'Expiring within 30 days' },
  { value: 'ALL', label: 'All Batches' },
];
const DEFAULT_FILTER = 3;

// A plain date has no time zone, so it is read as local midnight to show the same day everywhere.
const formatDay = (day) => new Date(`${day}T00:00:00`).toLocaleDateString();

const units = (count) => `${count} ${count === 1 ? 'unit' : 'units'}`;

/** daysLeft is counted by the backend: 0 is the last day to sell the batch, negative means it has expired. */
const ExpiryBadge = ({ daysLeft }) => {
  if (daysLeft === null) return <span className="text-muted">No expiry date</span>;
  if (daysLeft < 0) {
    return (
      <span className="stock-badge-table badge-out">
        <XCircle size={14} /> Expired
      </span>
    );
  }
  if (daysLeft <= DEFAULT_FILTER) {
    return (
      <span className="stock-badge-table badge-low">
        <AlertTriangle size={14} />{' '}
        {daysLeft === 0 ? 'Last day today' : `${daysLeft} ${daysLeft === 1 ? 'day' : 'days'} left`}
      </span>
    );
  }
  return (
    <span className="stock-badge-table badge-optimal">
      <CheckCircle2 size={14} /> {daysLeft} days left
    </span>
  );
};

/**
 * Stock batches with units left, earliest expiry first. Opens on what is expiring soon or already expired,
 * and lets staff write a whole batch off.
 */
export const StockBatchesPage = () => {
  const [batches, setBatches] = useState([]);
  const [page, setPage] = useState(0);
  const [pageInfo, setPageInfo] = useState({ totalPages: 0, totalElements: 0 });
  const [expiryFilter, setExpiryFilterState] = useState(DEFAULT_FILTER);

  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [lastUpdated, setLastUpdated] = useState(null);
  const [loadError, setLoadError] = useState(null);

  const [batchToWriteOff, setBatchToWriteOff] = useState(null);
  const [writingOff, setWritingOff] = useState(false);
  const [writeOffError, setWriteOffError] = useState(null);
  const [successMessage, setSuccessMessage] = useState(null);

  const latestRequest = useRef(0);

  const { searchText, setSearchText, appliedSearch } = useDelayedSearch(setPage);

  // Changing the filter starts again from the first page.
  const setExpiryFilter = (value) => {
    setExpiryFilterState(value);
    setPage(0);
  };

  const loadBatches = async (isManualRefresh = false) => {
    const requestId = ++latestRequest.current;
    if (isManualRefresh) setRefreshing(true);

    try {
      const data = await inventoryService.getBatches({ page, q: appliedSearch, expiringWithin: expiryFilter });
      if (requestId !== latestRequest.current) return;

      const info = pageMeta(data);
      // Writing off the last batch on a page leaves that page empty: step back to the one before.
      if (pageContent(data).length === 0 && page > 0) {
        setPage(Math.max(0, Math.min(page - 1, info.totalPages - 1)));
        return;
      }

      setBatches(pageContent(data));
      setPageInfo(info);
      setLoadError(null);
      setLastUpdated(new Date());
    } catch (err) {
      if (requestId !== latestRequest.current) return;
      console.error('Failed to load stock batches:', err);
      setLoadError(getErrorMessage(err, 'Unable to load stock batches. Please try again.'));
    } finally {
      if (requestId === latestRequest.current) {
        setLoading(false);
        setRefreshing(false);
      }
    }
  };

  useEffect(() => {
    loadBatches();
  }, [page, appliedSearch, expiryFilter]);

  const openWriteOff = (batch) => {
    setWriteOffError(null);
    setBatchToWriteOff(batch);
  };

  const closeWriteOff = () => {
    if (!writingOff) setBatchToWriteOff(null);
  };

  const handleWriteOff = async () => {
    setWritingOff(true);
    setWriteOffError(null);
    try {
      await inventoryService.writeOffBatch(batchToWriteOff.id);
      setSuccessMessage(`Batch #${batchToWriteOff.id} of ${batchToWriteOff.productName} was written off.`);
      setBatchToWriteOff(null);
      loadBatches();
    } catch (err) {
      setWriteOffError(getErrorMessage(err, 'Could not write off this batch. Please try again.'));
    } finally {
      setWritingOff(false);
    }
  };

  const showsEverything = expiryFilter === 'ALL' && appliedSearch === '';

  return (
    <div className="stock-history-page page-container">
      <Link to="/inventory/manage" className="back-link">
        <ArrowLeft size={16} /> Back to Manage Inventory
      </Link>

      <div className="dashboard-header-container">
        <div className="dashboard-title-area">
          <BackOfficeHeaderBadge lastUpdated={lastUpdated} />
          <h1>Stock Batches & Expiry</h1>
          <p className="dashboard-subtitle">
            Every delivery still in stock, earliest expiry first. Expired batches are no longer sold.
          </p>
        </div>

        <div className="dashboard-header-actions">
          <button
            onClick={() => loadBatches(true)}
            className="btn-secondary refresh-btn"
            disabled={refreshing || loading}
            title="Refresh stock batches"
          >
            <RefreshCw className={refreshing ? 'spinner' : ''} size={16} />
            <span>{refreshing ? 'Refreshing...' : 'Refresh'}</span>
          </button>
        </div>
      </div>

      {successMessage && (
        <div className="supplier-success-banner" role="status">
          <div className="flex items-center gap-2">
            <CheckCircle2 size={18} className="text-success" />
            <span>{successMessage}</span>
          </div>
          <button onClick={() => setSuccessMessage(null)} className="banner-close-btn" aria-label="Dismiss banner">
            <X size={14} />
          </button>
        </div>
      )}

      {loadError && (
        <div className="error-alert mb-4">
          <AlertCircle size={16} />
          <span>{loadError}</span>
        </div>
      )}

      <div className="inventory-toolbar card">
        <div className="toolbar-search-wrapper">
          <Search size={16} className="search-icon" />
          <input
            type="text"
            placeholder="Search by product, supplier, or batch ID (#1)..."
            value={searchText}
            onChange={(e) => setSearchText(e.target.value)}
            className="search-field"
            aria-label="Search stock batches"
            autoComplete="off"
            autoCorrect="off"
            spellCheck="false"
          />
          {searchText && (
            <button onClick={() => setSearchText('')} className="clear-search-btn" aria-label="Clear search">
              <X size={14} />
            </button>
          )}
        </div>

        <div className="toolbar-controls">
          <CustomSelect
            options={EXPIRY_FILTERS}
            value={expiryFilter}
            onChange={setExpiryFilter}
            icon={<CalendarClock size={14} />}
          />
        </div>
      </div>

      {loading ? (
        <div className="loading-state card">
          <RefreshCw className="spinner" size={36} />
          <p>Loading stock batches...</p>
        </div>
      ) : batches.length === 0 ? (
        !loadError && (
          <div className="empty-state card">
            <Package size={48} className="text-muted" />
            <h3>{showsEverything ? 'No Batches In Stock' : appliedSearch ? 'No Matching Batches' : 'Nothing Expiring Soon'}</h3>
            <p>
              {showsEverything
                ? 'Batches appear here when stock is recorded with Stock In.'
                : appliedSearch
                ? 'No batches matched your search and expiry filter.'
                : `No batch in stock has expired or expires within ${expiryFilter} days.`}
            </p>
            {!showsEverything && (
              <button
                onClick={() => {
                  setSearchText('');
                  setExpiryFilter('ALL');
                }}
                className="btn-secondary mt-3"
              >
                Show All Batches
              </button>
            )}
          </div>
        )
      ) : (
        <>
          <div className="table-responsive card inventory-table-card">
            <div className="table-header-strip">
              {/* The label is a flex container, which drops the spaces around <strong> without the inner span. */}
              <span className="table-count-label">
                <span>
                  Showing <strong>{batches.length}</strong> of <strong>{pageInfo.totalElements}</strong>{' '}
                  {pageInfo.totalElements === 1 ? 'batch' : 'batches'}
                </span>
              </span>
            </div>

            <table className="inventory-table">
              <thead>
                <tr>
                  <th>Batch</th>
                  <th>Product</th>
                  <th>Units Left</th>
                  <th>Expiry Date</th>
                  <th>Status</th>
                  <th>Supplier</th>
                  <th>Unit Cost</th>
                  <th>Received</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {batches.map((batch) => (
                  <tr key={batch.id} className="inventory-row">
                    <td>
                      <span className="tx-id-badge">#{batch.id}</span>
                    </td>
                    <td>
                      <div className="product-cell">
                        <span className="product-cell-name font-bold">{batch.productName}</span>
                        <span className="product-cell-id">ID: #{batch.productId}</span>
                      </div>
                    </td>
                    <td>
                      <span className="total-stock-number font-bold">
                        {batch.quantity} <span className="unit-label">units</span>
                      </span>
                    </td>
                    <td>
                      <span className="tx-date-cell">
                        {batch.expiresOn ? formatDay(batch.expiresOn) : <span className="text-muted">—</span>}
                      </span>
                    </td>
                    <td>
                      <ExpiryBadge daysLeft={batch.daysLeft} />
                    </td>
                    <td>
                      <span className="tx-remarks-text">
                        {batch.supplierName || <span className="text-muted">Not recorded</span>}
                      </span>
                    </td>
                    <td>
                      <span className="tx-remarks-text">
                        {batch.unitCost === null ? (
                          <span className="text-muted">Not recorded</span>
                        ) : (
                          `₹${Number(batch.unitCost).toFixed(2)}`
                        )}
                      </span>
                    </td>
                    <td>
                      <span className="tx-date-cell">{new Date(batch.receivedAt).toLocaleDateString()}</span>
                    </td>
                    <td>
                      <button
                        onClick={() => openWriteOff(batch)}
                        className="btn-sm btn-danger"
                        title="Remove what is left of this batch from stock"
                      >
                        Write Off
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <Pagination page={page} totalPages={pageInfo.totalPages} onPageChange={setPage} />
        </>
      )}

      {batchToWriteOff && (
        <div className="modal-overlay" onClick={closeWriteOff}>
          <div
            className="modal-container card confirmation-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="write-off-title"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="modal-header">
              <div className="modal-header-icon-title">
                <XCircle className="text-danger" size={22} />
                <h3 id="write-off-title">Write Off This Batch?</h3>
              </div>
              <button onClick={closeWriteOff} className="modal-close-btn" aria-label="Close dialog">
                <X size={20} />
              </button>
            </div>

            {writeOffError && (
              <div className="error-alert">
                <AlertCircle size={16} />
                <span>{writeOffError}</span>
              </div>
            )}

            <div className="confirmation-modal-body">
              <p>
                This removes the remaining <strong>{units(batchToWriteOff.quantity)}</strong> of{' '}
                <strong>{batchToWriteOff.productName}</strong> (batch #{batchToWriteOff.id}) from stock and records them
                as damage in the stock history.
                {batchToWriteOff.daysLeft === null || batchToWriteOff.daysLeft >= 0
                  ? ' This batch has not expired and can still be sold.'
                  : ''}
              </p>
            </div>

            <div className="modal-actions">
              <button type="button" onClick={closeWriteOff} className="btn-secondary" disabled={writingOff}>
                Cancel
              </button>
              <button type="button" onClick={handleWriteOff} className="btn-danger" disabled={writingOff}>
                {writingOff ? 'Processing...' : 'Yes, Write Off'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
