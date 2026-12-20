import React, { useEffect, useState, useMemo, useRef } from 'react';
import { stockTransactionService } from '../../services/stockTransactionService';
import Pagination from '../../components/common/Pagination';
import { pageContent, pageMeta } from '../../utils/paging';
import { BackOfficeHeaderBadge } from '../../components/common/BackOfficeHeaderBadge';
import { CustomSelect } from '../../components/common/CustomSelect';
import {
  History,
  RefreshCw,
  ArrowLeft,
  Search,
  Filter,
  X,
  ArrowUpRight,
  ArrowDownRight,
  Sliders,
  ShoppingBag,
  RotateCcw,
  AlertOctagon,
  ArrowUpDown,
} from 'lucide-react';
import { Link } from 'react-router-dom';

/**
 * Human-readable mapping and icons for Stock Transaction Types
 */
const TRANSACTION_TYPE_META = {
  PURCHASE: {
    label: 'Purchase (Stock In)',
    badgeClass: 'badge-tx-purchase',
    icon: <ArrowDownRight size={13} />,
    defaultPositive: true,
  },
  SALE: {
    label: 'Customer Sale',
    badgeClass: 'badge-tx-sale',
    icon: <ShoppingBag size={13} />,
    defaultPositive: false,
  },
  DAMAGE: {
    label: 'Damage / Spoilage',
    badgeClass: 'badge-tx-damage',
    icon: <AlertOctagon size={13} />,
    defaultPositive: false,
  },
  SUPPLIER_RETURN: {
    label: 'Supplier Return',
    badgeClass: 'badge-tx-return',
    icon: <ArrowUpRight size={13} />,
    defaultPositive: false,
  },
  RETURN: {
    label: 'Supplier Return',
    badgeClass: 'badge-tx-return',
    icon: <ArrowUpRight size={13} />,
    defaultPositive: false,
  },
  ADJUSTMENT: {
    label: 'Physical Adjustment',
    badgeClass: 'badge-tx-adjustment',
    icon: <Sliders size={13} />,
    defaultPositive: null, // Direction determined by signed quantity
  },
  ADJUST: {
    label: 'Stock Adjustment',
    badgeClass: 'badge-tx-adjustment',
    icon: <Sliders size={13} />,
    defaultPositive: null,
  },
  CANCEL: {
    label: 'Order Cancellation',
    badgeClass: 'badge-tx-cancel',
    icon: <RotateCcw size={13} />,
    defaultPositive: true,
  },
};

/**
 * StockHistoryPage Component (Issue #13: Stock History Audit Trail)
 *
 * Provides:
 * - Full audit trail sorted with newest transactions first.
 * - Enriched product names and ID mapping.
 * - Single-sign signed quantity display (+ for additions/purchases, - for deductions/sales/damages/returns).
 * - Clear human-readable transaction type labels and distinct badges.
 * - Client-side search and filtering by Product and Transaction Type with Reset Filters.
 * - Back-office visual language consistent with Inventory Manager Dashboard.
 */
// Backend sort for each "Order By" choice: newest first, product A–Z (newest first within a product), or ID.
const SORT_ORDERS = {
  DATE: ['createdAt,desc', 'id,desc'],
  PRODUCT: ['productName,asc', 'createdAt,desc'],
  ID: ['id,asc'],
};

export const StockHistoryPage = () => {
  const [rawTransactions, setRawTransactions] = useState([]);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [lastUpdated, setLastUpdated] = useState(null);

  // CHANGE: Transactions arrive one page at a time; the backend applies the search, type and sort.
  const [page, setPage] = useState(0);
  const [pageInfo, setPageInfo] = useState({ totalPages: 0, totalElements: 0 });

  // Filters & Sorting
  const [searchQuery, setSearchQuery] = useState('');
  const [appliedSearch, setAppliedSearch] = useState('');
  const [typeFilter, setTypeFilterState] = useState('ALL');
  const [orderBy, setOrderByState] = useState('DATE'); // 'DATE' | 'PRODUCT' | 'ID'

  const latestRequest = useRef(0);
  const hasLoaded = useRef(false);

  // Changing a filter or the order starts again from the first page.
  const setTypeFilter = (value) => {
    setTypeFilterState(value);
    setPage(0);
  };
  const setOrderBy = (value) => {
    setOrderByState(value);
    setPage(0);
  };

  // Apply the typed search after a short pause, starting again from the first page.
  const appliedSearchRef = useRef('');
  useEffect(() => {
    const timer = setTimeout(() => {
      const text = searchQuery.trim();
      if (text !== appliedSearchRef.current) {
        appliedSearchRef.current = text;
        setAppliedSearch(text);
        setPage(0);
      }
    }, 300);
    return () => clearTimeout(timer);
  }, [searchQuery]);

  // Each transaction carries its product name, so the product catalog is not needed.
  const fetchTransactionsAndProducts = async (isManualRefresh = false) => {
    const requestId = ++latestRequest.current;
    try {
      if (isManualRefresh) {
        setRefreshing(true);
      } else if (!hasLoaded.current) {
        setLoading(true);
      }

      const txData = await stockTransactionService.searchTransactions({
        page,
        size: 50,
        q: appliedSearch,
        type: typeFilter,
        sort: SORT_ORDERS[orderBy],
      });
      if (requestId !== latestRequest.current) return;

      setRawTransactions(pageContent(txData));
      setPageInfo(pageMeta(txData));
      hasLoaded.current = true;
      setLastUpdated(new Date());
    } catch (err) {
      console.error('Failed to load transaction history:', err);
    } finally {
      if (requestId === latestRequest.current) {
        setLoading(false);
        setRefreshing(false);
      }
    }
  };

  useEffect(() => {
    fetchTransactionsAndProducts();
  }, [page, appliedSearch, typeFilter, orderBy]);

  // Enriched transactions with resolved product names and normalized quantities
  const enrichedTransactions = useMemo(() => {
    return rawTransactions.map((tx) => {
      const typeKey = (tx.type || 'TRANSACTION').toUpperCase();
      const meta = TRANSACTION_TYPE_META[typeKey] || {
        label: tx.type || 'Transaction',
        badgeClass: 'badge-tx-default',
        icon: <History size={13} />,
        defaultPositive: null,
      };

      const rawQty = Number(tx.quantity ?? 0);
      const absQty = Math.abs(rawQty);

      let isPositive = false;
      let quantityText = '0';

      if (typeKey === 'PURCHASE' || typeKey === 'CANCEL') {
        isPositive = true;
        quantityText = `+${absQty}`;
      } else if (typeKey === 'ADJUSTMENT' || typeKey === 'ADJUST') {
        if (rawQty > 0) {
          isPositive = true;
          quantityText = `+${rawQty}`;
        } else if (rawQty < 0) {
          isPositive = false;
          quantityText = `-${absQty}`;
        } else {
          isPositive = true;
          quantityText = '0';
        }
      } else {
        // Deductions: SALE, DAMAGE, SUPPLIER_RETURN, RETURN, ORDER
        isPositive = false;
        quantityText = `-${absQty}`;
      }

      const prodId = tx.productId || tx.inventoryId;
      const productName = tx.productName ? tx.productName : `Product #${prodId || tx.id}`;

      return {
        ...tx,
        resolvedTypeKey: typeKey,
        typeLabel: meta.label,
        badgeClass: meta.badgeClass,
        typeIcon: meta.icon,
        productId: prodId,
        productName,
        isPositiveQuantity: isPositive,
        formattedQuantity: quantityText,
      };
    });
  }, [rawTransactions]);

  // The current page, already searched, filtered and sorted by the backend
  const filteredTransactions = enrichedTransactions;

  // Whether anything narrows the list (the order does not)
  const isFiltered = typeFilter !== 'ALL' || appliedSearch !== '';

  const hasActiveFilters =
    typeFilter !== 'ALL' || searchQuery.trim() !== '' || orderBy !== 'DATE';

  const handleResetFilters = () => {
    setSearchQuery('');
    setTypeFilter('ALL');
    setOrderBy('DATE');
  };

  return (
    <div className="stock-history-page page-container">
      {/* Sub-Page Back Navigation */}
      <Link to="/inventory/manage" className="back-link">
        <ArrowLeft size={16} /> Back to Manage Inventory
      </Link>

      {/* Page Header */}
      <div className="dashboard-header-container">
        <div className="dashboard-title-area">
          <BackOfficeHeaderBadge lastUpdated={lastUpdated} />
          <h1>Stock Transaction Audit Logs</h1>
          <p className="dashboard-subtitle">
            Complete historical audit trail of inventory movement, purchases, sales, damages, and calibrations
          </p>
        </div>

        <div className="dashboard-header-actions">
          <button
            onClick={() => fetchTransactionsAndProducts(true)}
            className="btn-secondary refresh-btn"
            disabled={refreshing || loading}
            title="Refresh transaction history"
          >
            <RefreshCw className={refreshing ? 'spinner' : ''} size={16} />
            <span>{refreshing ? 'Refreshing...' : 'Refresh'}</span>
          </button>
        </div>
      </div>

      {/* Filter & Search Toolbar */}
      <div className="inventory-toolbar card">
        {/* Search Field */}
        <div className="toolbar-search-wrapper">
          <Search size={16} className="search-icon" />
          <input
            type="text"
            placeholder="Search by product, transaction ID (#1), or remarks..."
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            className="search-field"
            id="history-search-input"
            aria-label="Search stock history"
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

        {/* Toolbar Controls */}
        <div className="toolbar-controls">
          {/* Transaction Type Filter */}
          <CustomSelect
            options={[
              { value: 'ALL', label: 'All Transaction Types' },
              { value: 'PURCHASE', label: 'Purchase (Stock In)' },
              { value: 'SALE', label: 'Customer Sale' },
              { value: 'DAMAGE', label: 'Damage / Spoilage' },
              { value: 'SUPPLIER_RETURN', label: 'Supplier Return' },
              { value: 'ADJUSTMENT', label: 'Stock Adjustment' },
              { value: 'CANCEL', label: 'Order Cancellation' },
            ]}
            value={typeFilter}
            onChange={setTypeFilter}
            icon={<Filter size={14} />}
          />

          {/* Order By Dropdown (same as Category Management) */}
          <CustomSelect
            options={[
              { value: 'DATE', label: 'Date & Time' },
              { value: 'PRODUCT', label: 'Product Name' },
              { value: 'ID', label: 'Transaction ID' },
            ]}
            value={orderBy}
            onChange={setOrderBy}
            icon={<ArrowUpDown size={14} />}
          />

          {/* Reset Filters Button */}
          {hasActiveFilters && (
            <button
              type="button"
              onClick={handleResetFilters}
              className="btn-reset-filters"
              title="Reset all filters"
            >
              <X size={14} /> Clear Filters
            </button>
          )}
        </div>
      </div>

      {/* Transaction Table & Statuses */}
      {loading ? (
        <div className="loading-state card">
          <RefreshCw className="spinner" size={36} />
          <p>Fetching stock transaction audit logs...</p>
        </div>
      ) : !isFiltered && pageInfo.totalElements === 0 ? (
        <div className="empty-state card">
          <History size={48} className="text-muted" />
          <h3>No Transactions Recorded</h3>
          <p>Stock transactions will appear here as inventory is purchased, sold, or adjusted.</p>
        </div>
      ) : filteredTransactions.length === 0 ? (
        <div className="empty-state card">
          <History size={48} className="text-muted" />
          <h3>No matching transactions found</h3>
          <p>No transaction records match your current filter and search criteria.</p>
          <button onClick={handleResetFilters} className="btn-secondary mt-3">
            Clear All Filters
          </button>
        </div>
      ) : (
        <>
        <div className="table-responsive card inventory-table-card">
          <div className="table-header-strip">
            <span className="table-count-label">
              Showing <strong>{filteredTransactions.length}</strong> of{' '}
              <strong>{pageInfo.totalElements}</strong> recorded transactions
            </span>
          </div>

          <table className="inventory-table">
            <thead>
              <tr>
                <th style={{ width: '80px' }}>Tx ID</th>
                <th style={{ minWidth: '170px' }}>Date & Time</th>
                <th style={{ minWidth: '220px' }}>Product</th>
                <th style={{ minWidth: '180px' }}>Transaction Type</th>
                <th style={{ minWidth: '120px' }}>Quantity</th>
                <th style={{ minWidth: '260px' }}>Remarks / Details</th>
              </tr>
            </thead>
            <tbody>
              {filteredTransactions.map((tx) => {
                return (
                  <tr key={tx.id} className="inventory-row">
                    {/* Transaction ID */}
                    <td>
                      <span className="tx-id-badge">#{tx.id}</span>
                    </td>

                    {/* Date & Time */}
                    <td>
                      <span className="tx-date-cell">
                        {tx.createdAt ? new Date(tx.createdAt).toLocaleString() : 'N/A'}
                      </span>
                    </td>

                    {/* Product Name & ID */}
                    <td>
                      <div className="product-cell">
                        <span className="product-cell-name font-bold">
                          {tx.productName}
                        </span>
                        {tx.productId && (
                          <span className="product-cell-id">
                            ID: #{tx.productId}
                          </span>
                        )}
                      </div>
                    </td>

                    {/* Human-readable Transaction Type Badge */}
                    <td>
                      <span className={`transaction-badge ${tx.badgeClass}`}>
                        {tx.typeIcon}
                        <span>{tx.typeLabel}</span>
                      </span>
                    </td>

                    {/* Signed Quantity with Green (+) / Red (-) Color */}
                    <td>
                      <span
                        className={`tx-quantity-cell font-bold ${
                          tx.isPositiveQuantity ? 'text-success' : 'text-danger'
                        }`}
                      >
                        {tx.formattedQuantity}{' '}
                        <span className="unit-label">units</span>
                      </span>
                    </td>

                    {/* Remarks / Details */}
                    <td>
                      <span className="tx-remarks-text">
                        {tx.reason || <span className="text-muted">—</span>}
                      </span>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
        <Pagination page={page} totalPages={pageInfo.totalPages} onPageChange={setPage} />
        </>
      )}
    </div>
  );
};
