import axiosInstance from '../api/axiosInstance';
import { listParams } from '../utils/paging';

/**
 * InventoryService
 * Manages inventory status, stock purchase, adjustments, damages, and supplier returns.
 */

export const inventoryService = {

  // One page of inventory rows, each with its product name and category.
  // Filters: q (#id, product name, category name), categoryId, stock (OUT | LOW | OK). Returns { content, page }.
  searchInventory: async (options = {}) => {
    const response = await axiosInstance.get('/api/inventory', { params: listParams(options) });
    return response.data;
  },

  // Counts and unit totals over the whole inventory (or what matches q / categoryId).
  getSummary: async (filters = {}) => {
    const params = {};
    if (filters.q && filters.q.trim()) params.q = filters.q.trim();
    if (filters.categoryId && filters.categoryId !== 'ALL') params.categoryId = filters.categoryId;
    const response = await axiosInstance.get('/api/inventory/summary', { params });
    return response.data;
  },

  // Get inventory for specific product
  getInventoryByProductId: async (productId) => {
    const response = await axiosInstance.get(`/api/inventory/${productId}`);
    return response.data;
  },

  // Get low-stock inventory items
  getLowStockProducts: async () => {
    const response = await axiosInstance.get('/api/inventory/low-stock');
    return response.data;
  },

  // Get out-of-stock items
  getOutOfStockProducts: async () => {
    const response = await axiosInstance.get('/api/inventory/out-of-stock');
    return response.data;
  },

  // One page of batches that still have units, earliest expiry first. Returns { content, page }.
  // Filters: q (#batch id, product, supplier), productId, expiringWithin (days; includes expired batches).
  getBatches: async (options = {}) => {
    const response = await axiosInstance.get('/api/inventory/batches', { params: listParams(options) });
    return response.data;
  },

  // Take everything left of a batch out of stock, recorded as damage
  writeOffBatch: async (batchId) => {
    const response = await axiosInstance.post(`/api/inventory/batches/${batchId}/write-off`);
    return response.data;
  },

  // Purchase new stock from supplier
  purchaseStock: async (productId, purchaseData) => {
    // Backend StockPurchaseRequest expects: { quantity, reason, supplierId, unitCost, expiresOn }; all but quantity optional
    const response = await axiosInstance.post(`/api/inventory/${productId}/purchase`, purchaseData);
    return response.data;
  },

  // Return stock to supplier
  returnStock: async (productId, returnData) => {
    // Backend SupplierReturnRequest expects: { quantity, reason }
    const response = await axiosInstance.post(`/api/inventory/${productId}/return`, returnData);
    return response.data;
  },

  // Adjust stock count manually
  adjustStock: async (productId, adjustData) => {
    // Backend StockAdjustmentRequest expects: { targetQuantity, reason }
    const response = await axiosInstance.post(`/api/inventory/${productId}/adjust`, adjustData);
    return response.data;
  },

  // Record damaged / expired stock
  recordDamage: async (productId, damageData) => {
    // Backend StockDamageRequest expects: { quantity, reason }
    const response = await axiosInstance.post(`/api/inventory/${productId}/damage`, damageData);
    return response.data;
  },

  // Update minimum stock alert threshold
  updateMinimumStock: async (productId, minimumStock) => {
    // Backend MinimumStockUpdateRequest expects field { minimumStock }
    const response = await axiosInstance.patch(`/api/inventory/${productId}/minimum-stock`, { minimumStock });
    return response.data;
  }
};
