import axiosInstance from '../api/axiosInstance';
import { listParams } from '../utils/paging';

/**
 * NEW FILE: OrderService
 * Encapsulates order placement, status tracking, cancellations, and order management.
 */

export const orderService = {
  // Create order (CUSTOMER)
  createOrder: async (orderData) => {
    // CHANGE: Backend CustomerOrderCreateRequest expects { contact, savedAddressId, paymentMethod, items: [{ productId, quantity }] }
    const response = await axiosInstance.post('/api/orders', orderData);
    return response.data; // CustomerOrderResponse
  },

  // Get all orders (ADMIN)
  getAllOrders: async () => {
    const response = await axiosInstance.get('/api/orders');
    return response.data;
  },

  // Get specific order details (CUSTOMER / ADMIN)
  getOrderById: async (id) => {
    const response = await axiosInstance.get(`/api/orders/${id}`);
    return response.data;
  },

  // The signed-in customer's own orders, one page at a time (newest first). Returns { content, page }.
  getMyOrders: async (options = {}) => {
    const response = await axiosInstance.get('/api/orders/me', {
      params: listParams({ sort: 'createdAt,desc', ...options }),
    });
    return response.data;
  },

  // Every customer's orders for staff, one page at a time (newest first). Filters: q, status (array), userId.
  searchOrders: async ({ status, ...options } = {}) => {
    const params = new URLSearchParams();
    Object.entries(listParams({ sort: 'createdAt,desc', ...options })).forEach(([key, value]) => params.append(key, value));
    (Array.isArray(status) ? status : status ? [status] : []).forEach((s) => params.append('status', s));
    const response = await axiosInstance.get('/api/orders', { params });
    return response.data;
  },

  // Orders per status matching the same search text, for status tab counts.
  getStatusCounts: async (q) => {
    const text = typeof q === 'string' ? q.trim() : '';
    const response = await axiosInstance.get('/api/orders/status-counts', { params: text ? { q: text } : {} });
    return response.data;
  },

  // Update order status (ADMIN)
  updateOrderStatus: async (id, status) => {
    // CHANGE: Backend OrderStatus enum: PLACED | CONFIRMED | PROCESSING | READY | DELIVERED | CANCELLED
    const response = await axiosInstance.patch(`/api/orders/${id}/status`, { status });
    return response.data;
  },

  // Cancel order (CUSTOMER / ADMIN)
  cancelOrder: async (id) => {
    const response = await axiosInstance.post(`/api/orders/${id}/cancel`);
    return response.data;
  }
};
