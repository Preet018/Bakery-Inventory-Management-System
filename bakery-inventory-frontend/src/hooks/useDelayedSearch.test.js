import { act, renderHook } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { useDelayedSearch } from './useDelayedSearch';

beforeEach(() => vi.useFakeTimers());
afterEach(() => vi.useRealTimers());

const type = (search, text) => act(() => search.current.setSearchText(text));
const pause = (ms) => act(() => vi.advanceTimersByTime(ms));

it('applies the trimmed text once typing pauses, and goes back to the first page', () => {
  const setPage = vi.fn();
  const { result } = renderHook(() => useDelayedSearch(setPage));

  type(result, 'c');
  pause(200);
  type(result, 'cake ');
  pause(200);
  expect(result.current).toMatchObject({ searchText: 'cake ', appliedSearch: '' });

  pause(100);
  expect(result.current.appliedSearch).toBe('cake');
  expect(setPage).toHaveBeenCalledExactlyOnceWith(0);
});

it('stays on the current page when only spaces change', () => {
  const setPage = vi.fn();
  const { result } = renderHook(() => useDelayedSearch(setPage));

  type(result, '   ');
  pause(300);

  expect(setPage).not.toHaveBeenCalled();
});
