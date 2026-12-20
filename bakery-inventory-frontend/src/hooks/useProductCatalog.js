import { useCallback, useEffect, useRef, useState } from 'react';
import { productService } from '../services/productService';
import { categoryService } from '../services/categoryService';
import { pageContent, pageMeta } from '../utils/paging';

const SEARCH_DELAY_MS = 300;

/**
 * One page of active products for the storefront, filtered on the server.
 *
 * Search text is sent after a short pause in typing, and changing the search or the category goes back
 * to the first page. While a later page loads, the current products stay on screen; `loading` is only
 * true until the first page (or a retry) arrives.
 *
 * @param {'name' | 'q'} searchParam - 'name' matches product names only; 'q' also matches #id, description,
 *   category and supplier.
 * @param {number} pageSize - products per page
 */
export const useProductCatalog = ({ searchParam = 'q', pageSize = 12 } = {}) => {
  const [categories, setCategories] = useState([]);
  const [products, setProducts] = useState([]);
  const [meta, setMeta] = useState({ page: 0, totalPages: 0, totalElements: 0 });
  const [page, setPage] = useState(0);
  const [searchQuery, setSearchQuery] = useState('');
  const [appliedSearch, setAppliedSearch] = useState('');
  const [selectedCategory, setSelectedCategoryState] = useState('ALL');
  const [loading, setLoading] = useState(true);
  const [fetching, setFetching] = useState(false);
  const [error, setError] = useState(null);
  const [reloadKey, setReloadKey] = useState(0);
  const latestRequest = useRef(0);

  // Categories are a short, unpaged list: load them once.
  useEffect(() => {
    categoryService
      .getAllCategories()
      .then((list) => setCategories(Array.isArray(list) ? list : []))
      .catch((err) => console.error('Failed to load categories:', err));
  }, []);

  // Apply the typed search after a pause, starting again from the first page.
  const appliedSearchRef = useRef('');
  useEffect(() => {
    const timer = setTimeout(() => {
      const text = searchQuery.trim();
      if (text !== appliedSearchRef.current) {
        appliedSearchRef.current = text;
        setAppliedSearch(text);
        setPage(0);
      }
    }, SEARCH_DELAY_MS);
    return () => clearTimeout(timer);
  }, [searchQuery]);

  const setSelectedCategory = useCallback((value) => {
    setSelectedCategoryState(value);
    setPage(0);
  }, []);

  useEffect(() => {
    const requestId = ++latestRequest.current;
    setFetching(true);

    productService
      .searchProducts({
        page,
        size: pageSize,
        active: true,
        categoryId: selectedCategory,
        [searchParam]: appliedSearch,
      })
      .then((data) => {
        if (requestId !== latestRequest.current) return;
        setProducts(pageContent(data));
        setMeta(pageMeta(data));
        setError(null);
      })
      .catch((err) => {
        if (requestId !== latestRequest.current) return;
        console.error('Error fetching catalog:', err);
        setError(
          err.response?.data?.message ||
            'Unable to load the bakery catalog. Please check your connection and try again.'
        );
      })
      .finally(() => {
        if (requestId !== latestRequest.current) return;
        setFetching(false);
        setLoading(false);
      });
  }, [page, pageSize, selectedCategory, appliedSearch, searchParam, reloadKey]);

  const reload = useCallback(() => {
    setLoading(true);
    setReloadKey((key) => key + 1);
  }, []);

  // Each product carries its category's name for the product card.
  const categoryNames = Object.fromEntries(categories.map((c) => [c.id, c.name]));
  const productsWithCategory = products.map((p) => ({
    ...p,
    categoryName: categoryNames[p.categoryId] || 'Artisan BaeCurry',
  }));

  const hasFilters = appliedSearch !== '' || selectedCategory !== 'ALL';

  return {
    products: productsWithCategory,
    categories,
    page: meta.page,
    totalPages: meta.totalPages,
    totalElements: meta.totalElements,
    setPage,
    searchQuery,
    setSearchQuery,
    selectedCategory,
    setSelectedCategory,
    loading,
    fetching,
    error,
    reload,
    // Nothing for sale at all, as opposed to nothing matching the filters.
    catalogEmpty: !hasFilters && meta.totalElements === 0,
  };
};
