import React, { useEffect, useState, useRef } from 'react';
import { useAuth } from '../../context/AuthContext';
import { orderService } from '../../services/orderService';
import Pagination from '../../components/common/Pagination';
import { OrderActionDialog } from '../../components/orders/OrderActionDialog';
import { OrderDetailsModal } from '../../components/orders/OrderDetailsModal';
import { OrdersTable } from '../../components/orders/OrdersTable';
import { CANCELLABLE_STATUSES, ORDER_STATUS_META } from '../../components/orders/orderStatus';
import { pageContent, pageMeta } from '../../utils/paging';
import { BackOfficeHeaderBadge } from '../../components/common/BackOfficeHeaderBadge';
import { getErrorMessage } from '../../utils/apiError';
import { ShoppingBag, RefreshCw, Search, X, CheckCircle2, XCircle, Clock } from 'lucide-react';
import { useDelayedSearch } from '../../hooks/useDelayedSearch';

// Which order statuses each status tab (KPI card) lists; ALL sends no status filter.
const STATUS_TAB_GROUPS = {
  ALL: [],
  PLACED: ['PLACED', 'PENDING_PAYMENT'],
  IN_PROGRESS: ['CONFIRMED', 'PROCESSING', 'READY'],
  DELIVERED: ['DELIVERED'],
  CANCELLED: ['CANCELLED'],
};

/**
 * AdminOrderManagementPage Component
 * Back-Office Order Management for Admin and Inventory Managers.
 *
 * Capabilities:
 * - High-level Order Metrics (Total, Placed, In Preparation, Delivered, Cancelled)
 * - Search filter (by Order #ID, Customer Name, Email, Address, Status)
 * - Status tab filters (All, Placed, In Preparation, Delivered, Cancelled)
 * - Full Order Details modal with customer details, delivery address, items table, and payment summary.
 * - Strict status transition controls complying with backend business rules.
 * - Order cancellation capability with safety confirmation.
 */
export const AdminOrderManagementPage = () => {
  const { isAdmin, isInventoryManager } = useAuth();
  const [orders, setOrders] = useState([]);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [lastUpdated, setLastUpdated] = useState(null);

  // Orders arrive one page at a time; the backend applies the search and status tab.
  const [page, setPage] = useState(0);
  const [pageInfo, setPageInfo] = useState({ totalPages: 0, totalElements: 0 });
  const [statusCounts, setStatusCounts] = useState({});

  // Search & Filter State
  const [statusFilter, setStatusFilterState] = useState('ALL');

  // Modal State
  const [selectedOrder, setSelectedOrder] = useState(null);
  const [confirmDialog, setConfirmDialog] = useState(null); // { order, action: 'STATUS_UPDATE' | 'CANCEL', targetStatus?, label? }
  const [actionLoading, setActionLoading] = useState(false);
  const [actionError, setActionError] = useState(null);
  const [successBanner, setSuccessBanner] = useState(null);

  const latestRequest = useRef(0);
  const hasLoaded = useRef(false);

  // Changing the status tab starts again from the first page.
  const setStatusFilter = (value) => {
    setStatusFilterState(value);
    setPage(0);
  };

  const { searchText: searchQuery, setSearchText: setSearchQuery, appliedSearch } = useDelayedSearch(setPage);

  // Fetch the current page of orders (newest first) and the per-status counts for the KPI cards
  const fetchOrdersAndCatalog = async (isManualRefresh = false) => {
    const requestId = ++latestRequest.current;
    try {
      if (isManualRefresh) {
        setRefreshing(true);
      } else if (!hasLoaded.current) {
        setLoading(true);
      }

      const [ordersData, countsData] = await Promise.all([
        orderService.searchOrders({
          page,
          size: 20,
          q: appliedSearch,
          status: STATUS_TAB_GROUPS[statusFilter],
        }),
        orderService.getStatusCounts().catch((err) => {
          console.error('Error fetching order counts:', err);
          return null;
        }),
      ]);
      if (requestId !== latestRequest.current) return;

      const pageOrders = pageContent(ordersData);
      setOrders(pageOrders);
      setPageInfo(pageMeta(ordersData));
      if (countsData) setStatusCounts(countsData);

      // Refresh currently open modal if any
      if (selectedOrder) {
        const refreshedCurrent = pageOrders.find((o) => o.id === selectedOrder.id);
        if (refreshedCurrent) {
          setSelectedOrder(refreshedCurrent);
        }
      }

      hasLoaded.current = true;
      setLastUpdated(new Date());
    } catch (err) {
      console.error('Failed to load orders:', err);
    } finally {
      if (requestId === latestRequest.current) {
        setLoading(false);
        setRefreshing(false);
      }
    }
  };

  useEffect(() => {
    fetchOrdersAndCatalog();
  }, [page, appliedSearch, statusFilter]);

  // Summary Metrics (all orders, from the backend's per-status counts)
  const countOf = (...statuses) => statuses.reduce((sum, s) => sum + (Number(statusCounts[s]) || 0), 0);
  const totalOrders = Object.values(statusCounts).reduce((sum, n) => sum + (Number(n) || 0), 0);
  // Include both PLACED and PENDING_PAYMENT under New/Placed orders metric
  const placedOrders = countOf('PLACED', 'PENDING_PAYMENT');
  const inProgressOrders = countOf('CONFIRMED', 'PROCESSING', 'READY');
  const deliveredOrders = countOf('DELIVERED');
  const cancelledOrders = countOf('CANCELLED');

  // The current page, already searched and filtered by the backend
  const filteredOrders = orders;

  const hasActiveFilters = statusFilter !== 'ALL' || searchQuery.trim() !== '';

  const handleResetFilters = () => {
    setSearchQuery('');
    setStatusFilter('ALL');
  };

  // Open Order Details Modal
  const handleOpenDetails = (order) => {
    setSelectedOrder(order);
    setActionError(null);
  };

  const handleCloseDetails = () => {
    setSelectedOrder(null);
    setActionError(null);
  };

  // Status Transition Action Trigger (Inventory Manager only)
  const handleTriggerStatusChange = (order, targetStatus, label) => {
    if (!isInventoryManager) return;
    setConfirmDialog({
      order,
      action: 'STATUS_UPDATE',
      targetStatus,
      label,
    });
    setActionError(null);
  };

  // Cancel Action Trigger (Admin and Inventory Manager for eligible orders)
  const handleTriggerCancel = (order) => {
    if (!isAdmin && !isInventoryManager) return;
    const currentStatus = order?.orderStatus || order?.status;
    if (!CANCELLABLE_STATUSES.includes(currentStatus)) return;

    setConfirmDialog({
      order,
      action: 'CANCEL',
      label: 'Cancel Order',
    });
    setActionError(null);
  };

  // Confirm and Execute Action
  const handleConfirmAction = async () => {
    if (!confirmDialog) return;
    const { order, action, targetStatus } = confirmDialog;

    if (action === 'STATUS_UPDATE' && !isInventoryManager) return;
    if (action === 'CANCEL' && !isAdmin && !isInventoryManager) return;

    setActionLoading(true);
    setActionError(null);

    try {
      if (action === 'STATUS_UPDATE') {
        const updated = await orderService.updateOrderStatus(order.id, targetStatus);
        setSuccessBanner(`Order #${order.id} status updated to ${ORDER_STATUS_META[targetStatus]?.label || targetStatus}.`);
        if (selectedOrder && selectedOrder.id === order.id) {
          setSelectedOrder(updated);
        }
      } else if (action === 'CANCEL') {
        const updated = await orderService.cancelOrder(order.id);
        setSuccessBanner(`Order #${order.id} has been cancelled successfully. Any captured Razorpay payment has been fully refunded.`);
        if (selectedOrder && selectedOrder.id === order.id) {
          setSelectedOrder(updated);
        }
      }

      setConfirmDialog(null);
      fetchOrdersAndCatalog();
      setTimeout(() => setSuccessBanner(null), 5000);
    } catch (err) {
      console.error('Order action failed:', err);
      setActionError(getErrorMessage(err, 'Failed to execute order action. Please check the order state and try again.'));
    } finally {
      setActionLoading(false);
    }
  };

  return (
    <div className="admin-orders-page page-container">
      {/* Page Header */}
      <div className="dashboard-header-container">
        <div className="dashboard-title-area">
          <BackOfficeHeaderBadge lastUpdated={lastUpdated} />
          <h1>Customer Order Management</h1>
          <p className="dashboard-subtitle">
            Track incoming customer purchases, review delivery addresses, update fulfillment statuses, and manage order lifecycles
          </p>
        </div>

        <div className="dashboard-header-actions">
          <button
            onClick={() => fetchOrdersAndCatalog(true)}
            className="btn-secondary refresh-btn"
            disabled={refreshing || loading}
            title="Refresh order records"
          >
            <RefreshCw className={refreshing ? 'spinner' : ''} size={16} />
            <span>{refreshing ? 'Refreshing...' : 'Refresh'}</span>
          </button>
        </div>
      </div>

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
            aria-label="Dismiss notification"
          >
            <X size={14} />
          </button>
        </div>
      )}

      {/* Summary KPI Cards */}
      <div className="metrics-grid admin-orders-metrics-grid">
        {/* Total Orders */}
        <div
          className={`metric-card card ${statusFilter === 'ALL' ? 'active-metric metric-card-all' : ''}`}
          onClick={() => setStatusFilter('ALL')}
          role="button"
          tabIndex={0}
        >
          <div className="metric-icon-wrapper icon-blue">
            <ShoppingBag size={24} />
          </div>
          <div className="metric-info">
            <div className="metric-value">{totalOrders}</div>
            <div className="metric-label">Total Orders</div>
            <div className="metric-subtext">All historical customer orders</div>
          </div>
        </div>

        {/* Placed / New Orders */}
        <div
          className={`metric-card card ${statusFilter === 'PLACED' ? 'active-metric metric-card-low' : ''}`}
          onClick={() => setStatusFilter(statusFilter === 'PLACED' ? 'ALL' : 'PLACED')}
          role="button"
          tabIndex={0}
        >
          <div className="metric-icon-wrapper icon-amber">
            <Clock size={24} />
          </div>
          <div className="metric-info">
            <div className="metric-value">{placedOrders}</div>
            <div className="metric-label">New / Placed</div>
            <div className="metric-subtext">Awaiting store confirmation</div>
          </div>
        </div>

        {/* In-Progress Orders */}
        <div
          className={`metric-card card ${statusFilter === 'IN_PROGRESS' ? 'active-metric metric-card-purple' : ''}`}
          onClick={() => setStatusFilter(statusFilter === 'IN_PROGRESS' ? 'ALL' : 'IN_PROGRESS')}
          role="button"
          tabIndex={0}
        >
          <div className="metric-icon-wrapper icon-purple">
            <RefreshCw size={24} />
          </div>
          <div className="metric-info">
            <div className="metric-value">{inProgressOrders}</div>
            <div className="metric-label">In Preparation</div>
            <div className="metric-subtext">Confirmed, Baking, or Ready</div>
          </div>
        </div>

        {/* Completed / Delivered Orders */}
        <div
          className={`metric-card card ${statusFilter === 'DELIVERED' ? 'active-metric metric-card-optimal' : ''}`}
          onClick={() => setStatusFilter(statusFilter === 'DELIVERED' ? 'ALL' : 'DELIVERED')}
          role="button"
          tabIndex={0}
        >
          <div className="metric-icon-wrapper icon-green">
            <CheckCircle2 size={24} />
          </div>
          <div className="metric-info">
            <div className="metric-value">{deliveredOrders}</div>
            <div className="metric-label">Delivered</div>
            <div className="metric-subtext">Fulfilled and completed</div>
          </div>
        </div>

        {/* Cancelled Orders */}
        <div
          className={`metric-card card ${statusFilter === 'CANCELLED' ? 'active-metric metric-card-out' : ''}`}
          onClick={() => setStatusFilter(statusFilter === 'CANCELLED' ? 'ALL' : 'CANCELLED')}
          role="button"
          tabIndex={0}
        >
          <div className="metric-icon-wrapper icon-red">
            <XCircle size={24} />
          </div>
          <div className="metric-info">
            <div className="metric-value">{cancelledOrders}</div>
            <div className="metric-label">Cancelled</div>
            <div className="metric-subtext">Stock released back to inventory</div>
          </div>
        </div>
      </div>

      {/* Search Toolbar */}
      <div className="inventory-toolbar card mb-6">
        <div className="toolbar-search-wrapper" style={{ width: '100%' }}>
          <Search size={16} className="search-icon" />
          <input
            type="text"
            placeholder="Search by Order ID (#101), username, city, or product name..."
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            className="search-field"
            aria-label="Search orders"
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

      {/* Orders Data Table */}
      {loading ? (
        <div className="loading-state card">
          <RefreshCw className="spinner" size={36} />
          <p>Loading order records...</p>
        </div>
      ) : totalOrders === 0 && !hasActiveFilters ? (
        <div className="empty-state card">
          <ShoppingBag size={48} className="text-muted" />
          <h3>No Orders Placed Yet</h3>
          <p>When customers purchase bakery products from the storefront, their orders will appear here for processing.</p>
        </div>
      ) : filteredOrders.length === 0 ? (
        <div className="empty-state card">
          <ShoppingBag size={48} className="text-muted" />
          <h3>No matching orders found</h3>
          <p>No orders matched your search or status filter criteria.</p>
          <button onClick={handleResetFilters} className="btn-secondary mt-3">
            Clear All Filters
          </button>
        </div>
      ) : (
        <>
          <OrdersTable
            orders={filteredOrders}
            total={pageInfo.totalElements}
            busy={actionLoading}
            onCancel={handleTriggerCancel}
            onView={handleOpenDetails}
          />
          <Pagination page={page} totalPages={pageInfo.totalPages} onPageChange={setPage} />
        </>
      )}

      {/* Dialogs */}
      {selectedOrder && (
        <OrderDetailsModal
          order={selectedOrder}
          error={actionError}
          busy={actionLoading}
          canAdvance={isInventoryManager}
          onAdvance={handleTriggerStatusChange}
          onCancel={handleTriggerCancel}
          onClose={handleCloseDetails}
        />
      )}

      {confirmDialog && (isAdmin || isInventoryManager) && (
        <OrderActionDialog
          request={confirmDialog}
          error={actionError}
          busy={actionLoading}
          onConfirm={handleConfirmAction}
          onClose={() => setConfirmDialog(null)}
        />
      )}
    </div>
  );
};
