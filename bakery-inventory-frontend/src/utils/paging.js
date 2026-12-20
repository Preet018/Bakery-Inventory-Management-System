/**
 * Helpers for the backend's paged list format:
 * { content: [...], page: { size, number, totalElements, totalPages } }
 * Plain arrays (unpaged endpoints) are accepted too.
 */

export const DEFAULT_PAGE_SIZE = 20;

/** The rows of a page, or [] for anything unexpected. */
export const pageContent = (data) => {
  if (Array.isArray(data)) return data;
  return Array.isArray(data?.content) ? data.content : [];
};

/** Zero-based page number, page size, total rows and total pages. */
export const pageMeta = (data) => {
  const rows = pageContent(data);
  return {
    page: data?.page?.number ?? 0,
    size: data?.page?.size ?? rows.length,
    totalElements: data?.page?.totalElements ?? rows.length,
    totalPages: data?.page?.totalPages ?? (rows.length > 0 ? 1 : 0),
  };
};

/**
 * Query parameters for a list request; blank or 'ALL' filter values are left out. An array value
 * (e.g. several sort orders or statuses) becomes a repeated parameter: sort=a&sort=b.
 */
export const listParams = ({ page = 0, size = DEFAULT_PAGE_SIZE, sort, ...filters } = {}) => {
  const params = new URLSearchParams();
  params.append('page', page);
  params.append('size', size);

  const add = (key, value) => {
    if (value === undefined || value === null || value === 'ALL') return;
    if (typeof value === 'string' && value.trim() === '') return;
    params.append(key, typeof value === 'string' ? value.trim() : value);
  };

  [].concat(sort ?? []).forEach((order) => add('sort', order));
  Object.entries(filters).forEach(([key, value]) => {
    [].concat(value ?? []).forEach((item) => add(key, item));
  });
  return params;
};
