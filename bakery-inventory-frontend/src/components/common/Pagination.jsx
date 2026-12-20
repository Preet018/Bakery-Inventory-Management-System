import React from 'react';
import { ChevronLeft, ChevronRight } from 'lucide-react';

/**
 * Previous / "Page X of Y" / Next control for paged lists, built from the existing
 * small secondary buttons. Renders nothing when everything fits on one page.
 *
 * @param {number} page - zero-based current page
 * @param {number} totalPages - total number of pages
 * @param {(page: number) => void} onPageChange - called with the zero-based page to show
 * @param {boolean} [disabled] - disables both buttons, e.g. while a page is loading
 */
const Pagination = ({ page, totalPages, onPageChange, disabled = false }) => {
  if (!totalPages || totalPages <= 1) return null;

  const isFirst = page <= 0;
  const isLast = page >= totalPages - 1;

  return (
    <nav className="pagination-bar" aria-label="Pagination">
      <button
        type="button"
        className="btn-secondary btn-sm"
        onClick={() => onPageChange(page - 1)}
        disabled={disabled || isFirst}
        aria-label="Previous page"
      >
        <ChevronLeft size={15} /> Previous
      </button>

      <span className="pagination-status" aria-live="polite">
        Page {page + 1} of {totalPages}
      </span>

      <button
        type="button"
        className="btn-secondary btn-sm"
        onClick={() => onPageChange(page + 1)}
        disabled={disabled || isLast}
        aria-label="Next page"
      >
        Next <ChevronRight size={15} />
      </button>
    </nav>
  );
};

export default Pagination;
