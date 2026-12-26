import axiosInstance from '../api/axiosInstance';
import { listParams } from '../utils/paging';

/**
 * StockTransactionService
 * Fetch audit logs of all inventory transactions.
 */

export const stockTransactionService = {
  // One page of stock transactions. Filters: q (#id, product name, reason, username), type, productId, categoryId,
  // orderId, from / to (YYYY-MM-DD). sort may be a list, e.g. ['productName,asc', 'createdAt,desc'].
  // Returns { content, page }.
  searchTransactions: async (options = {}) => {
    const response = await axiosInstance.get('/api/stock-transactions', { params: listParams(options) });
    return response.data;
  },
};
