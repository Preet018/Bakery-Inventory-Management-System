import React, { useEffect, useState, useMemo, useRef } from 'react';
import { productService } from '../../services/productService';
import { categoryService } from '../../services/categoryService';
import { supplierService } from '../../services/supplierService';
import { BackOfficeHeaderBadge } from '../../components/common/BackOfficeHeaderBadge';
import { AdminProductCard } from '../../components/products/AdminProductCard';
import { ProductFormModal } from '../../components/products/ProductFormModal';
import { ProductImagesModal } from '../../components/products/ProductImagesModal';
import { ProductStatusDialog } from '../../components/products/ProductStatusDialog';
import Pagination from '../../components/common/Pagination';
import { pageContent, pageMeta } from '../../utils/paging';
import { getErrorMessage } from '../../utils/apiError';
import { Package, Plus, RefreshCw, Search, X, CheckCircle2, XCircle, AlertCircle } from 'lucide-react';
import { useDelayedSearch } from '../../hooks/useDelayedSearch';

// Backend "active" filter for each status tab; ALL sends none.
const STATUS_FILTER_ACTIVE = { ALL: undefined, ACTIVE: true, INACTIVE: false };
/**
 * ProductManagementPage Component
 * Admin Product Management
 *
 * Dedicated back-office catalog management page for ADMIN users.
 * Provides:
 * 1. Product listing (Active and Inactive products)
 * 2. 3 KPI cards (Total Products, Active Products, Inactive Products)
 * 3. Search (by ID, Name, Category, Supplier) and filtering (Status, Category)
 * 4. Create product with multipart image upload
 * 5. Edit product metadata (Name, Description, Price, Category, Supplier)
 * 6. Product lifecycle activation / deactivation with confirmation
 * 7. Product gallery image management (add images, remove image with validation)
 */
export const ProductManagementPage = () => {
  const [products, setProducts] = useState([]);
  // Products arrive one page at a time; the backend applies the search, status and category.
  const [page, setPage] = useState(0);
  const [pageInfo, setPageInfo] = useState({ totalPages: 0, totalElements: 0 });
  const [counts, setCounts] = useState({ total: 0, active: 0 });
  const [categories, setCategories] = useState([]);
  const [suppliers, setSuppliers] = useState([]);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [lastUpdated, setLastUpdated] = useState(null);
  const [pageError, setPageError] = useState(null);
  const [successMsg, setSuccessMsg] = useState(null);

  // Search & Filter state
  const [statusFilter, setStatusFilterState] = useState('ALL'); // 'ALL' | 'ACTIVE' | 'INACTIVE'
  const [categoryFilter, setCategoryFilterState] = useState('ALL');

  // Changing a filter starts again from the first page.
  const setStatusFilter = (value) => {
    setStatusFilterState(value);
    setPage(0);
  };
  const setCategoryFilter = (value) => {
    setCategoryFilterState(value);
    setPage(0);
  };

  const { searchText: searchQuery, setSearchText: setSearchQuery, appliedSearch } = useDelayedSearch(setPage);

  const latestRequest = useRef(0);
  const hasLoaded = useRef(false);

  // Open dialogs
  const [showCreateModal, setShowCreateModal] = useState(false);
  const [editProduct, setEditProduct] = useState(null);
  const [imagesProduct, setImagesProduct] = useState(null);
  const [statusActionProduct, setStatusActionProduct] = useState(null);
  const [statusToggling, setStatusToggling] = useState(false);

  // Maps for fast category/supplier name lookup
  const categoriesMap = useMemo(() => {
    const map = {};
    categories.forEach((c) => {
      map[c.id] = c.name;
    });
    return map;
  }, [categories]);

  const suppliersMap = useMemo(() => {
    const map = {};
    suppliers.forEach((s) => {
      map[s.id] = s.name;
    });
    return map;
  }, [suppliers]);

  // Categories and suppliers for names, filters and the product form: short lists, loaded once (and on Refresh)
  const fetchReferenceData = async () => {
    const [categoriesData, suppliersData] = await Promise.all([
      categoryService.getAllCategories().catch(() => []),
      supplierService.searchSuppliers({ page: 0, size: 100, sort: 'name' }).catch(() => null),
    ]);
    setCategories(Array.isArray(categoriesData) ? categoriesData : []);
    setSuppliers(pageContent(suppliersData));
  };

  // Fetch the current page of products and the active / total counts for the KPI cards
  const fetchData = async (isManual = false) => {
    const requestId = ++latestRequest.current;
    try {
      if (isManual) {
        setRefreshing(true);
      } else if (!hasLoaded.current) {
        setLoading(true);
      }
      setPageError(null);

      const [productsData, allData, activeData] = await Promise.all([
        productService.searchProducts({
          page,
          size: 20,
          q: appliedSearch,
          active: STATUS_FILTER_ACTIVE[statusFilter],
          categoryId: categoryFilter,
        }),
        productService.searchProducts({ page: 0, size: 1 }),
        productService.searchProducts({ page: 0, size: 1, active: true }),
        isManual || !hasLoaded.current ? fetchReferenceData() : null,
      ]);
      if (requestId !== latestRequest.current) return;

      setProducts(pageContent(productsData));
      setPageInfo(pageMeta(productsData));
      setCounts({ total: pageMeta(allData).totalElements, active: pageMeta(activeData).totalElements });
      hasLoaded.current = true;
      setLastUpdated(new Date());
    } catch (err) {
      if (requestId !== latestRequest.current) return;
      console.error('Failed to load product management data:', err);
      setPageError(
        err.response?.data?.message ||
          'Failed to load products. Please check server connection.'
      );
    } finally {
      if (requestId === latestRequest.current) {
        setLoading(false);
        setRefreshing(false);
      }
    }
  };

  useEffect(() => {
    fetchData();
  }, [page, appliedSearch, statusFilter, categoryFilter]);

  // Auto-dismiss success message
  useEffect(() => {
    if (successMsg) {
      const timer = setTimeout(() => setSuccessMsg(null), 5000);
      return () => clearTimeout(timer);
    }
  }, [successMsg]);

  // The current page, already searched and filtered by the backend
  const filteredProducts = products;

  // KPI Calculations (all products, counted by the backend)
  const totalCount = counts.total;
  const activeCount = counts.active;
  const inactiveCount = Math.max(0, counts.total - counts.active);

  const handleClearFilters = () => {
    setSearchQuery('');
    setStatusFilter('ALL');
    setCategoryFilter('ALL');
  };
  const handleCreated = (created) => {
    setProducts((prev) => [created, ...prev]);
    fetchData(); // refresh the counts and the filtered page
    setSuccessMsg(`Product "${created.name}" created successfully.`);
    setLastUpdated(new Date());
    setShowCreateModal(false);
  };

  const handleUpdated = (updated) => {
    setProducts((prev) =>
      prev.map((p) => (p.id === updated.id ? { ...p, ...updated } : p))
    );
    setSuccessMsg(`Product "${updated.name}" updated successfully.`);
    setLastUpdated(new Date());
    setEditProduct(null);
  };

  // Keeps the list and the open gallery in step after pictures are added or removed
  const handleImagesChange = (productId, change) => {
    const apply = (p) => (p?.id === productId ? { ...p, images: change(p.images || []) } : p);
    setProducts((prev) => prev.map(apply));
    setImagesProduct(apply);
  };

  const handleConfirmStatusToggle = async () => {
    if (!statusActionProduct) return;

    setStatusToggling(true);
    try {
      let updated;
      if (statusActionProduct.isActive) {
        updated = await productService.deactivateProduct(statusActionProduct.id);
        setSuccessMsg(`Product "${statusActionProduct.name}" deactivated.`);
      } else {
        updated = await productService.activateProduct(statusActionProduct.id);
        setSuccessMsg(`Product "${statusActionProduct.name}" activated.`);
      }

      setProducts((prev) =>
        prev.map((p) => (p.id === updated.id ? { ...p, ...updated } : p))
      );
      fetchData(); // refresh the counts and the filtered page
      setLastUpdated(new Date());
      setStatusActionProduct(null);
    } catch (err) {
      console.error('Failed to change product status:', err);
      setStatusActionProduct(null);
      setPageError(getErrorMessage(err, 'Failed to update product status.'));
    } finally {
      setStatusToggling(false);
    }
  };

  return (
    <div className="product-management-page page-container">
      {/* Page Header */}
      <div className="dashboard-header-container">
        <div className="dashboard-title-area">
          <BackOfficeHeaderBadge lastUpdated={lastUpdated} />
          <h1>Product Management</h1>
          <p className="dashboard-subtitle">
            Manage bakery catalog products, pricing, categories, suppliers, availability status, and gallery images
          </p>
        </div>

        <div className="dashboard-header-actions">
          <button
            onClick={() => fetchData(true)}
            className="btn-secondary refresh-btn"
            disabled={refreshing || loading}
            title="Refresh Products"
          >
            <RefreshCw size={16} className={refreshing ? 'spinner' : ''} />
            <span>{refreshing ? 'Refreshing...' : 'Refresh'}</span>
          </button>

          <button
            onClick={() => setShowCreateModal(true)}
            className="btn-primary create-product-btn"
            id="create-product-btn"
          >
            <Plus size={18} />
            <span>Create Product</span>
          </button>
        </div>
      </div>

      {/* Global Success / Error Banners */}
      {successMsg && (
        <div className="alert alert-success mt-2 mb-3">
          <CheckCircle2 size={18} />
          <span>{successMsg}</span>
        </div>
      )}

      {pageError && (
        <div className="alert alert-danger mt-2 mb-3">
          <AlertCircle size={18} />
          <span>{pageError}</span>
        </div>
      )}

      {/* 3 KPI Summary Cards */}
      <div className="metrics-grid admin-staff-metrics-grid mb-6">
        {/* Total Products */}
        <div
          className={`metric-card card ${statusFilter === 'ALL' ? 'active-metric metric-card-all' : ''}`}
          onClick={() => setStatusFilter('ALL')}
          role="button"
          tabIndex={0}
        >
          <div className="metric-icon-wrapper icon-blue">
            <Package size={24} />
          </div>
          <div className="metric-info">
            <div className="metric-value">{loading ? '...' : totalCount}</div>
            <div className="metric-label">Total Products</div>
            <div className="metric-subtext">All registered catalog items</div>
          </div>
        </div>

        {/* Active Products */}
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
            <div className="metric-value">{loading ? '...' : activeCount}</div>
            <div className="metric-label">Active Products</div>
            <div className="metric-subtext">Live on public storefront</div>
          </div>
        </div>

        {/* Inactive Products */}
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
            <div className="metric-value">{loading ? '...' : inactiveCount}</div>
            <div className="metric-label">Inactive Products</div>
            <div className="metric-subtext">Hidden from customer catalog</div>
          </div>
        </div>
      </div>

      {/* Search and Filters Toolbar */}
      <div className="inventory-toolbar card mb-6">
        <div className="toolbar-search-wrapper" style={{ flex: 1 }}>
          <Search size={16} className="search-icon" />
          <input
            type="text"
            placeholder="Search by Product ID (#1), name, category, or supplier..."
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            className="search-field"
            id="product-search-input"
            aria-label="Search products"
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

      {/* Product Results Count Strip */}
      {!loading && products.length > 0 && (
        <div className="table-header-strip mb-4" style={{ borderRadius: 'var(--radius-sm, 8px)', border: '1px solid var(--color-border, #E5E7EB)' }}>
          <span className="table-count-label">
            Showing&nbsp;<strong>{filteredProducts.length}</strong>&nbsp;of&nbsp;<strong>{pageInfo.totalElements}</strong>&nbsp;products
          </span>
        </div>
      )}

      {/* Product Cards Listing (Directory Layout) */}
      <div className="product-cards-container">
        {loading ? (
          <div className="card loading-state table-loading-state">
            <RefreshCw size={28} className="spinner text-primary" />
            <p>Loading bakery products...</p>
          </div>
        ) : totalCount === 0 ? (
          <div className="card empty-state empty-table-state">
            <div className="empty-icon-circle">
              <Package size={36} />
            </div>
            <h3>No Products Found</h3>
            <p>Your bakery product catalog is currently empty. Add your first product to get started.</p>
            <button onClick={() => setShowCreateModal(true)} className="btn-primary mt-3">
              <Plus size={16} />
              <span>Create First Product</span>
            </button>
          </div>
        ) : filteredProducts.length === 0 ? (
          <div className="card empty-state empty-table-state">
            <div className="empty-icon-circle">
              <Search size={36} />
            </div>
            <h3>No Matching Products</h3>
            <p>No products match your search query or filter selection.</p>
            <button onClick={handleClearFilters} className="btn-secondary mt-3">
              Reset All Filters
            </button>
          </div>
        ) : (
          <div className="product-cards-list">
            {filteredProducts.map((product) => (
              <AdminProductCard
                key={product.id}
                product={product}
                categoriesMap={categoriesMap}
                suppliersMap={suppliersMap}
                onEdit={setEditProduct}
                onManageImages={setImagesProduct}
                onToggleStatus={setStatusActionProduct}
              />
            ))}
          </div>
        )}
        {!loading && filteredProducts.length > 0 && (
          <Pagination page={page} totalPages={pageInfo.totalPages} onPageChange={setPage} />
        )}
      </div>

      {/* Dialogs */}
      {showCreateModal && (
        <ProductFormModal
          categories={categories}
          suppliers={suppliers}
          onClose={() => setShowCreateModal(false)}
          onSaved={handleCreated}
        />
      )}

      {editProduct && (
        <ProductFormModal
          product={editProduct}
          categories={categories}
          suppliers={suppliers}
          onClose={() => setEditProduct(null)}
          onSaved={handleUpdated}
        />
      )}

      {imagesProduct && (
        <ProductImagesModal
          product={imagesProduct}
          onClose={() => setImagesProduct(null)}
          onImagesChange={handleImagesChange}
          onSuccess={setSuccessMsg}
        />
      )}

      {statusActionProduct && (
        <ProductStatusDialog
          product={statusActionProduct}
          submitting={statusToggling}
          onConfirm={handleConfirmStatusToggle}
          onClose={() => setStatusActionProduct(null)}
        />
      )}
    </div>
  );
};
