import React, { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  AlertCircle,
  AlertTriangle,
  ArrowLeft,
  ArrowRight,
  CalendarClock,
  IndianRupee,
  Package,
  RefreshCw,
  ShoppingBag,
  Trash2,
  TrendingUp,
  XCircle,
} from 'lucide-react';
import { dashboardService } from '../../services/dashboardService';
import { BackOfficeHeaderBadge } from '../../components/common/BackOfficeHeaderBadge';
import { CustomSelect } from '../../components/common/CustomSelect';
import { RevenueChart } from '../../components/charts/RevenueChart';
import { useAuth } from '../../context/AuthContext';
import { getErrorMessage } from '../../utils/apiError';
import { formatDay, formatMoney, formatMoneyRounded, formatUnits } from '../../utils/format';

const PERIODS = [
  { value: 7, label: 'Last 7 days' },
  { value: 30, label: 'Last 30 days' },
  { value: 90, label: 'Last 90 days' },
];

const Metric = ({ icon: Icon, tone, value, label, subtext }) => (
  <div className="metric-card card" style={{ cursor: 'default' }}>
    <div className={`metric-icon-wrapper ${tone}`}>
      <Icon size={24} />
    </div>
    <div className="metric-info">
      <div className="metric-value">{value}</div>
      <div className="metric-label">{label}</div>
      <div className="metric-subtext">{subtext}</div>
    </div>
  </div>
);

const TableCard = ({ title, action, children }) => (
  <div className="card inventory-table-card mb-6">
    <div className="table-header-strip">
      <span className="table-count-label">
        <strong>{title}</strong>
      </span>
      {action}
    </div>
    {children}
  </div>
);

const SalesSection = ({ sales }) => {
  const [showTable, setShowTable] = useState(false);
  const { days = [], bestSellers = [], orders } = sales;

  return (
    <div className="admin-section mb-6">
      <div className="section-header-row mb-3">
        <h2 className="section-title">Sales</h2>
        <p className="section-subtitle">Paid orders on the day they were placed. Refunded orders are left out.</p>
      </div>

      <div className="metrics-grid">
        <Metric
          icon={IndianRupee}
          tone="icon-green"
          value={formatMoneyRounded(sales.revenue)}
          label="Revenue"
          subtext="From paid orders"
        />
        <Metric icon={ShoppingBag} tone="icon-blue" value={orders} label="Orders" subtext="Paid and not refunded" />
        <Metric
          icon={TrendingUp}
          tone="icon-purple"
          value={orders ? formatMoneyRounded(sales.averageOrderValue) : '—'}
          label="Average Order Value"
          subtext="Revenue per order"
        />
      </div>

      {!orders ? (
        <div className="empty-state card">
          <ShoppingBag size={48} className="text-muted" />
          <h3>No Sales Yet</h3>
          <p>No paid orders were placed in this period.</p>
        </div>
      ) : (
        <>
          <TableCard
            title="Revenue by Day"
            action={
              <button onClick={() => setShowTable((shown) => !shown)} className="btn-sm btn-secondary">
                {showTable ? 'Show Chart' : 'Show Table'}
              </button>
            }
          >
            {showTable ? (
              <div className="table-responsive" style={{ maxHeight: '320px', overflowY: 'auto' }}>
                <table className="inventory-table">
                  <thead>
                    <tr>
                      <th>Day</th>
                      <th>Orders</th>
                      <th>Revenue</th>
                    </tr>
                  </thead>
                  <tbody>
                    {days.toReversed().map((day) => (
                      <tr key={day.date} className="inventory-row">
                        <td>{formatDay(day.date)}</td>
                        <td>{day.orders}</td>
                        <td>{formatMoney(day.revenue)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            ) : (
              <RevenueChart days={days} />
            )}
          </TableCard>

          <TableCard title="Best Sellers">
            <div className="table-responsive">
              <table className="inventory-table">
                <thead>
                  <tr>
                    <th>Product</th>
                    <th>Units Sold</th>
                    <th>Revenue</th>
                  </tr>
                </thead>
                <tbody>
                  {bestSellers.map((product) => (
                    <tr key={product.productId} className="inventory-row">
                      <td className="font-bold">{product.productName}</td>
                      <td>{product.units}</td>
                      <td>{formatMoney(product.revenue)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </TableCard>
        </>
      )}
    </div>
  );
};

/** What wasted units cost, without claiming ₹0 for units whose cost nobody recorded. */
const wasteCost = ({ cost, units, unitsWithoutCost }, format = formatMoney) =>
  units > 0 && units === unitsWithoutCost ? 'Not recorded' : format(cost);

const WasteSection = ({ waste }) => {
  const { topProducts = [], unitsWithoutCost } = waste;

  return (
    <div className="admin-section mb-6">
      <div className="section-header-row flex-between mb-3">
        <div>
          <h2 className="section-title">Waste & Expiring Stock</h2>
          <p className="section-subtitle">Damaged and written-off stock, priced at what its delivery cost</p>
        </div>

        <Link to="/inventory/batches" className="btn-secondary btn-sm" title="See batches by expiry date">
          <span>Batches & Expiry</span>
          <ArrowRight size={14} />
        </Link>
      </div>

      <div className="metrics-grid">
        <Metric
          icon={IndianRupee}
          tone="icon-red"
          value={wasteCost(waste, formatMoneyRounded)}
          label="Waste Cost"
          subtext={
            unitsWithoutCost > 0
              ? `Leaves out ${formatUnits(unitsWithoutCost)} with no recorded cost`
              : 'Lost in this period'
          }
        />
        <Metric
          icon={Trash2}
          tone="icon-amber"
          value={waste.units}
          label="Units Wasted"
          subtext="Damaged or written off in this period"
        />
        <Metric
          icon={XCircle}
          tone="icon-red"
          value={waste.expiredUnits}
          label="Expired Units"
          subtext="In stock now, waiting to be written off"
        />
        <Metric
          icon={AlertTriangle}
          tone="icon-amber"
          value={waste.expiringUnits}
          label="Expiring Soon"
          subtext={`Units with ${waste.expiringWithinDays} days or less left`}
        />
      </div>

      {topProducts.length === 0 ? (
        <div className="empty-state card">
          <Package size={48} className="text-muted" />
          <h3>Nothing Wasted</h3>
          <p>No stock was damaged or written off in this period.</p>
        </div>
      ) : (
        <TableCard title="Most Wasted Products">
          <div className="table-responsive">
            <table className="inventory-table">
              <thead>
                <tr>
                  <th>Product</th>
                  <th>Units Wasted</th>
                  <th>Cost</th>
                </tr>
              </thead>
              <tbody>
                {topProducts.map((product) => (
                  <tr key={product.productId} className="inventory-row">
                    <td className="font-bold">{product.productName}</td>
                    <td>{product.units}</td>
                    <td>
                      {wasteCost(product)}
                      {product.unitsWithoutCost > 0 && product.unitsWithoutCost < product.units && (
                        <span className="text-muted"> + {formatUnits(product.unitsWithoutCost)} with no recorded cost</span>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </TableCard>
      )}
    </div>
  );
};

/** Sales and waste for the admin; inventory managers see waste only, and the backend refuses them the sales. */
export const ReportsPage = () => {
  const { isAdmin } = useAuth();
  const [days, setDays] = useState(30);
  const [report, setReport] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [lastUpdated, setLastUpdated] = useState(null);
  const latestRequest = useRef(0);

  const loadReport = async () => {
    const requestId = ++latestRequest.current;
    setLoading(true);

    try {
      const [waste, sales] = await Promise.all([
        dashboardService.getWaste(days),
        isAdmin ? dashboardService.getSales(days) : null,
      ]);
      if (requestId !== latestRequest.current) return;

      setReport({ waste, sales });
      setError(null);
      setLastUpdated(new Date());
    } catch (err) {
      if (requestId !== latestRequest.current) return;
      console.error('Failed to load the report:', err);
      // The figures on screen may belong to another period, so they go rather than mislead.
      setReport(null);
      setError(getErrorMessage(err, 'Unable to load the report. Please try again.'));
    } finally {
      if (requestId === latestRequest.current) setLoading(false);
    }
  };

  useEffect(() => {
    loadReport();
  }, [days, isAdmin]);

  return (
    <div className="admin-dashboard-page page-container">
      <Link to={isAdmin ? '/admin' : '/inventory/dashboard'} className="back-link">
        <ArrowLeft size={16} /> Back to Dashboard
      </Link>

      <div className="dashboard-header-container">
        <div className="dashboard-title-area">
          <BackOfficeHeaderBadge lastUpdated={lastUpdated} />
          <h1>{isAdmin ? 'Sales & Waste' : 'Waste Report'}</h1>
          <p className="dashboard-subtitle">
            {isAdmin
              ? 'What the bakery earned, what sold best and what was thrown away'
              : 'What was thrown away and what is about to expire'}
          </p>
        </div>

        <div className="dashboard-header-actions">
          <CustomSelect options={PERIODS} value={days} onChange={setDays} icon={<CalendarClock size={14} />} />
          <button
            onClick={loadReport}
            className="btn-secondary refresh-btn"
            disabled={loading}
            title="Refresh the report"
          >
            <RefreshCw className={loading ? 'spinner' : ''} size={16} />
            <span>{loading ? 'Refreshing...' : 'Refresh'}</span>
          </button>
        </div>
      </div>

      {error && (
        <div className="error-alert mb-4">
          <AlertCircle size={16} />
          <span>{error}</span>
        </div>
      )}

      {report ? (
        // The previous period stays in place, dimmed, while the next one loads.
        <div style={{ opacity: loading ? 0.5 : 1 }} aria-busy={loading}>
          {report.sales && <SalesSection sales={report.sales} />}
          <WasteSection waste={report.waste} />
        </div>
      ) : (
        loading && (
          <div className="loading-state admin-table-container admin-empty-container card my-6">
            <RefreshCw className="spinner" size={32} />
            <p className="mt-3 text-muted">Loading the report...</p>
          </div>
        )
      )}
    </div>
  );
};
