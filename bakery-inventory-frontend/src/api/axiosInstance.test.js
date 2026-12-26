import axios, { AxiosError } from 'axios';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import axiosInstance from './axiosInstance';
import { makeToken, saveSession } from '../test/tokens';

// A stand-in for the backend, plugged in where axios would open a connection, so the real interceptors run.
const originalAdapters = [axios.defaults.adapter, axiosInstance.defaults.adapter];
let requests;
let respond;

const adapter = async (config) => {
  const request = {
    path: config.url.replace('http://localhost:8080', ''),
    token: config.headers.Authorization?.replace('Bearer ', ''),
  };
  requests.push(request);
  const { status = 200, data = {} } = await respond(request);
  const response = { status, data, config, headers: {}, statusText: '' };
  if (status >= 400) {
    throw new AxiosError(`Status ${status}`, 'ERR_BAD_REQUEST', config, {}, response);
  }
  return response;
};

const callsTo = (path) => requests.filter((request) => request.path === path);

beforeEach(() => {
  requests = [];
  axios.defaults.adapter = adapter;
  axiosInstance.defaults.adapter = adapter;
  vi.spyOn(console, 'warn').mockImplementation(() => {});
});

afterEach(() => {
  [axios.defaults.adapter, axiosInstance.defaults.adapter] = originalAdapters;
});

describe('session renewal', () => {
  it('sends the saved token and does not renew one that is still valid', async () => {
    const token = saveSession();
    respond = () => ({});

    await axiosInstance.get('/api/orders/me');

    expect(requests).toEqual([{ path: '/api/orders/me', token }]);
  });

  it('renews a token that is about to expire before sending the request', async () => {
    saveSession({ expiresIn: 10 });
    const renewed = makeToken();
    respond = ({ path }) => (path === '/api/auth/refresh' ? { data: { accessToken: renewed } } : {});

    await axiosInstance.get('/api/orders/me');

    expect(requests.map((r) => r.path)).toEqual(['/api/auth/refresh', '/api/orders/me']);
    expect(requests[1].token).toBe(renewed);
    expect(localStorage.getItem('bakery_token')).toBe(renewed);
  });

  it('renews once and replays the request when the backend answers 401', async () => {
    const old = saveSession();
    const renewed = makeToken({ expiresIn: 1800 });
    respond = ({ path, token }) => {
      if (path === '/api/auth/refresh') return { data: { accessToken: renewed } };
      return token === renewed ? { data: 'my orders' } : { status: 401 };
    };

    const { data } = await axiosInstance.get('/api/orders/me');

    expect(data).toBe('my orders');
    expect(callsTo('/api/orders/me').map((r) => r.token)).toEqual([old, renewed]);
  });

  it('shares one renewal between requests that fail together, as each refresh token works only once', async () => {
    saveSession();
    const renewed = makeToken({ expiresIn: 1800 });
    respond = ({ path, token }) => {
      if (path === '/api/auth/refresh') return { data: { accessToken: renewed } };
      return token === renewed ? {} : { status: 401 };
    };

    await Promise.all([
      axiosInstance.get('/api/orders/me'),
      axiosInstance.get('/api/addresses'),
      axiosInstance.get('/api/dashboard/stats'),
    ]);

    expect(callsTo('/api/auth/refresh')).toHaveLength(1);
  });

  it('does not loop when the renewed token is rejected too', async () => {
    saveSession();
    respond = ({ path }) =>
      path === '/api/auth/refresh' ? { data: { accessToken: makeToken({ expiresIn: 1800 }) } } : { status: 401 };

    await expect(axiosInstance.get('/api/orders/me')).rejects.toMatchObject({ response: { status: 401 } });

    expect(callsTo('/api/orders/me')).toHaveLength(2);
    expect(callsTo('/api/auth/refresh')).toHaveLength(1);
  });

  it('signs out when the session cannot be renewed', async () => {
    saveSession();
    const expired = vi.fn();
    window.addEventListener('bakery:session-expired', expired, { once: true });
    respond = () => ({ status: 401 });

    await expect(axiosInstance.get('/api/orders/me')).rejects.toBeTruthy();

    expect(expired).toHaveBeenCalledOnce();
    expect(localStorage.getItem('bakery_token')).toBeNull();
  });

  it('leaves a failed sign-in alone: no renewal, and the backend message is kept', async () => {
    respond = () => ({ status: 401, data: { message: 'Invalid username or password' } });

    await expect(axiosInstance.post('/api/auth/login', {})).rejects.toMatchObject({
      userMessage: 'Invalid username or password',
    });

    expect(requests).toHaveLength(1);
  });
});
