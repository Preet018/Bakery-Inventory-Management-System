import { act, renderHook, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider, useAuth } from './AuthContext';
import { renewSession } from '../api/axiosInstance';
import { authService } from '../services/authService';
import { makeToken, saveSession } from '../test/tokens';

vi.mock('../api/axiosInstance', () => ({ renewSession: vi.fn() }));
vi.mock('../services/authService', () => ({ authService: { logout: vi.fn() } }));

const renderAuth = () => renderHook(() => useAuth(), { wrapper: AuthProvider }).result;

beforeEach(() => {
  renewSession.mockReset();
  authService.logout.mockReset().mockResolvedValue();
});

describe('AuthProvider', () => {
  it('starts signed out without a saved session', () => {
    expect(renderAuth().current).toMatchObject({ isAuthenticated: false, user: null });
  });

  it('restores a saved session, taking the role from the token and not from the saved user', () => {
    saveSession({ username: 'asha', role: 'CUSTOMER' });
    localStorage.setItem('bakery_user', JSON.stringify({ username: 'asha', role: 'ADMIN' }));

    const auth = renderAuth();

    expect(auth.current).toMatchObject({ isAuthenticated: true, isCustomer: true, isAdmin: false });
    expect(renewSession).not.toHaveBeenCalled();
  });

  it('clears a malformed token', () => {
    localStorage.setItem('bakery_token', 'not-a-token');

    expect(renderAuth().current.isAuthenticated).toBe(false);
    expect(localStorage.getItem('bakery_token')).toBeNull();
  });

  it('signs in with the login response', () => {
    const auth = renderAuth();

    act(() => auth.current.login({ accessToken: makeToken(), username: 'asha', role: 'ROLE_INVENTORY_MANAGER' }));

    expect(auth.current).toMatchObject({ isAuthenticated: true, isInventoryManager: true });
    expect(auth.current.user.username).toBe('asha');
  });

  it('keeps the session when an expired token can be renewed on load', async () => {
    saveSession({ expiresIn: -60 });
    renewSession.mockResolvedValue(makeToken());

    const auth = renderAuth();
    await act(async () => {});

    expect(renewSession).toHaveBeenCalledOnce();
    expect(auth.current.isAuthenticated).toBe(true);
  });

  it('ends the session when an expired token cannot be renewed on load', async () => {
    saveSession({ expiresIn: -60 });
    renewSession.mockResolvedValue(null);

    const auth = renderAuth();

    await waitFor(() => expect(auth.current.isAuthenticated).toBe(false));
    expect(localStorage.getItem('bakery_token')).toBeNull();
  });

  it('follows renewals and expiry reported by the API client', () => {
    saveSession();
    const auth = renderAuth();
    const renewed = makeToken({ expiresIn: 1800 });

    act(() => {
      window.dispatchEvent(
        new CustomEvent('bakery:session-renewed', { detail: { accessToken: renewed, username: 'asha', role: 'CUSTOMER' } })
      );
    });
    expect(auth.current.token).toBe(renewed);

    act(() => {
      window.dispatchEvent(new Event('bakery:session-expired'));
    });
    expect(auth.current.isAuthenticated).toBe(false);
  });

  it('signs out at once, even if the server cannot be told', () => {
    saveSession();
    authService.logout.mockRejectedValue(new Error('offline'));
    const auth = renderAuth();

    act(() => auth.current.logout());

    expect(authService.logout).toHaveBeenCalledOnce();
    expect(auth.current.isAuthenticated).toBe(false);
    expect(localStorage.getItem('bakery_token')).toBeNull();
  });
});
