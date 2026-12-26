import { useEffect, useRef, useState } from 'react';

const SEARCH_DELAY_MS = 300;

/**
 * Text for a search box on a paged list. `searchText` follows every keystroke; `appliedSearch` is the
 * trimmed text to send to the server, updated after a short pause in typing. Applying a new search goes
 * back to the first page in the same update, so the list is only fetched once.
 *
 * @param {(page: number) => void} setPage - the list's page setter (must be stable, e.g. from useState)
 */
export const useDelayedSearch = (setPage) => {
  const [searchText, setSearchText] = useState('');
  const [appliedSearch, setAppliedSearch] = useState('');
  const appliedRef = useRef('');

  useEffect(() => {
    const timer = setTimeout(() => {
      const text = searchText.trim();
      if (text !== appliedRef.current) {
        appliedRef.current = text;
        setAppliedSearch(text);
        setPage(0);
      }
    }, SEARCH_DELAY_MS);
    return () => clearTimeout(timer);
  }, [searchText, setPage]);

  return { searchText, setSearchText, appliedSearch };
};
