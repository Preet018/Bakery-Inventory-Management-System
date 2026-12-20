import React from 'react';
import { ProductCard } from '../../components/products/ProductCard';
import { CustomSelect } from '../../components/common/CustomSelect';
import Pagination from '../../components/common/Pagination';
import { useProductCatalog } from '../../hooks/useProductCatalog';
import { Search, RefreshCw, Filter, AlertCircle, ShoppingBag } from 'lucide-react';

/**
 * ProductsPage (Bakery Catalog)
 *
 * Full customer-facing bakery catalog page.
 * Loads one page of active products at a time from the backend, which also applies:
 *   - Search by product number, name or description
 *   - Category filtering
 *   - Loading, loaded, empty, and API error/retry states
 */
export const ProductsPage = () => {
  const {
    products,
    categories,
    page,
    totalPages,
    setPage,
    searchQuery,
    setSearchQuery,
    selectedCategory,
    setSelectedCategory,
    loading,
    fetching,
    error,
    reload: loadCatalog,
    catalogEmpty,
  } = useProductCatalog({ searchParam: 'q', pageSize: 12 });

  const goToPage = (nextPage) => {
    setPage(nextPage);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  return (
    <div className="products-page page-container">
      <div className="page-header">
        <h1>Bakery Catalog</h1>
        <p>Explore our freshly baked artisan breads, cakes, cookies, and pastries</p>
      </div>

      {/* Filter and Search Toolbar */}
      <div className="catalog-toolbar card">
        <div className="search-input-wrapper">
          <Search size={18} className="search-icon" />
          <input
            type="text"
            placeholder="Search sourdough, chocolate cake, croissants..."
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            className="search-field"
            id="public-catalog-search-input"
            aria-label="Search bakery items"
            autoComplete="off"
            autoCorrect="off"
            spellCheck="false"
          />
        </div>

        <CustomSelect
          options={[
            { value: 'ALL', label: 'All Categories' },
            ...categories.map((c) => ({ value: c.id, label: c.name }))
          ]}
          value={selectedCategory}
          onChange={setSelectedCategory}
          icon={<Filter size={16} />}
        />
      </div>

      {/* ========================================================
          CATALOG CONTENT STATES (Loading / Error / Empty / Grid)
          ======================================================== */}

      {/* 1. Loading State */}
      {loading && (
        <div className="loading-state">
          <RefreshCw className="spinner" size={32} />
          <p>Loading fresh bakery catalog...</p>
        </div>
      )}

      {/* 2. Error State with Retry Button */}
      {!loading && error && (
        <div className="empty-state card">
          <AlertCircle size={48} className="text-danger" />
          <h3>Failed to Load Catalog</h3>
          <p>{error}</p>
          <button onClick={loadCatalog} className="btn-primary">
            <RefreshCw size={16} /> Try Again
          </button>
        </div>
      )}

      {/* 3. Empty Catalog from Backend */}
      {!loading && !error && catalogEmpty && (
        <div className="empty-state card">
          <ShoppingBag size={48} />
          <h3>No Bakery Items Available</h3>
          <p>We are currently restocking our bakery. Please check back shortly!</p>
          <button onClick={loadCatalog} className="btn-secondary">
            <RefreshCw size={16} /> Refresh
          </button>
        </div>
      )}

      {/* 4. Empty Filter Results */}
      {!loading && !error && !catalogEmpty && products.length === 0 && (
        <div className="empty-state card">
          <h3>No matching bakery items found</h3>
          <p>Try searching for a different item or clear your search filters.</p>
          <button
            onClick={() => {
              setSearchQuery('');
              setSelectedCategory('ALL');
            }}
            className="btn-secondary"
          >
            Reset Filters
          </button>
        </div>
      )}

      {/* 5. Products Loaded Grid */}
      {!loading && !error && products.length > 0 && (
        <>
          <div className="product-grid">
            {products.map((product) => (
              <ProductCard key={product.id} product={product} />
            ))}
          </div>
          <Pagination page={page} totalPages={totalPages} onPageChange={goToPage} disabled={fetching} />
        </>
      )}
    </div>
  );
};
