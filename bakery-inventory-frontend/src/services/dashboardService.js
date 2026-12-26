import axiosInstance from '../api/axiosInstance';

/**
 * Dashboard counts computed by the backend (/api/dashboard/stats), returned in the same shapes the
 * dashboards used to build by downloading every order and inventory row.
 */
export const dashboardService = {
  getStats: async () => {
    const response = await axiosInstance.get('/api/dashboard/stats');
    return response.data;
  },

  /** Admin only. Revenue, orders and best sellers over the last `days` days, today included. */
  getSales: async (days) => {
    const response = await axiosInstance.get('/api/dashboard/sales', { params: { days } });
    return response.data;
  },

  /** Damaged and written-off stock over the last `days` days, and the units at risk now. */
  getWaste: async (days) => {
    const response = await axiosInstance.get('/api/dashboard/waste', { params: { days } });
    return response.data;
  },
};

const count = (byStatus, ...statuses) => statuses.reduce((sum, s) => sum + (Number(byStatus?.[s]) || 0), 0);

/** { total, placed, inProgress, delivered, cancelled } — total includes every status, as before. */
export const toOrderStats = (stats) => {
  const byStatus = stats?.ordersByStatus || {};
  return {
    total: Object.values(byStatus).reduce((sum, n) => sum + (Number(n) || 0), 0),
    placed: count(byStatus, 'PLACED'),
    inProgress: count(byStatus, 'CONFIRMED', 'PROCESSING', 'READY'),
    delivered: count(byStatus, 'DELIVERED'),
    cancelled: count(byStatus, 'CANCELLED'),
  };
};

/** { total, optimal, lowStock, outOfStock } — low stock excludes out of stock, as before. */
export const toInventoryStats = (stats) => {
  const total = Number(stats?.inventoryItems) || 0;
  const lowStock = Number(stats?.lowStockItems) || 0;
  const outOfStock = Number(stats?.outOfStockItems) || 0;
  return { total, optimal: Math.max(0, total - lowStock - outOfStock), lowStock, outOfStock };
};

/** { total, active, inactive } inventory managers. */
export const toManagerStats = (stats) => {
  const total = Number(stats?.inventoryManagers) || 0;
  const active = Number(stats?.activeInventoryManagers) || 0;
  return { total, active, inactive: Math.max(0, total - active) };
};
