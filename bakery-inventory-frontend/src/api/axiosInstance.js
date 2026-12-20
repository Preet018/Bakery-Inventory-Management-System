import axios from 'axios';
import { getErrorMessage, getFieldErrors } from '../utils/apiError';
import { parseJwt } from '../utils/authUtils';

/**
 * Centralized Axios Instance
 *
 * Axios automatically:
 * 1. Uses the Spring Boot backend URL (VITE_API_BASE_URL, defaulting to local development).
 * 2. Adds the JWT token to requests, renewing it first when it is about to expire.
 * 3. On a 401, renews the session once from the refresh-token cookie and retries; signs out only if that fails.
 * 4. Normalizes API error responses into user-safe messages.
 */

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080').replace(/\/+$/, '');

const axiosInstance = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    'Content-Type': 'application/json',
  },
  // Sends and stores the httpOnly refresh-token cookie, which the backend scopes to /api/auth.
  withCredentials: true,
  // Global 30-second timeout. The backend sends OTP emails via
  // synchronous JavaMailSender.send(), which can block the HTTP response
  // for 5–15+ seconds during SMTP TLS handshake. Without a timeout, the
  // UI would hang indefinitely if SMTP is unresponsive.
  timeout: 30000,
});

// =========================================================
// SESSION RENEWAL: one shared refresh at a time
// =========================================================
const isAuthRequest = (url = '') => url.includes('/api/auth/');

// Renew this long before expiry so a request never leaves with a token that dies on the way.
const RENEW_BEFORE_MS = 30 * 1000;

const isExpiringSoon = (token) => {
  const exp = parseJwt(token)?.exp;
  return Boolean(exp) && exp * 1000 - RENEW_BEFORE_MS < Date.now();
};

let refreshInFlight = null;

/**
 * Exchanges the refresh-token cookie for a new access token. Concurrent callers share one request,
 * because the backend accepts each refresh token only once. Resolves to the new token, or null when
 * the session cannot be renewed.
 */
const renewSession = () => {
  if (!refreshInFlight) {
    refreshInFlight = axios
      .post(`${API_BASE_URL}/api/auth/refresh`, null, { withCredentials: true, timeout: 15000 })
      .then(({ data }) => {
        localStorage.setItem('bakery_token', data.accessToken);
        // AuthContext keeps its state in step with the new token.
        window.dispatchEvent(new CustomEvent('bakery:session-renewed', { detail: data }));
        return data.accessToken;
      })
      .catch(() => null)
      .finally(() => {
        refreshInFlight = null;
      });
  }
  return refreshInFlight;
};

const endSession = () => {
  localStorage.removeItem('bakery_token');
  localStorage.removeItem('bakery_user');
  // Tell AuthContext that the session expired
  window.dispatchEvent(new Event('bakery:session-expired'));
};

// =========================================================
// REQUEST INTERCEPTOR: Attach JWT token to requests
// =========================================================
axiosInstance.interceptors.request.use(
  async (config) => {
    let token = localStorage.getItem('bakery_token');

    if (token && !isAuthRequest(config.url) && isExpiringSoon(token)) {
      token = (await renewSession()) || token;
    }

    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  },
  (error) => {
    return Promise.reject(error);
  }
);

// =========================================================
// RESPONSE INTERCEPTOR: Handle 401 / 403 errors and normalize messages
// =========================================================
axiosInstance.interceptors.response.use(
  (response) => response,
  async (error) => {
    const status = error.response?.status;
    const url = error.config?.url || '';

    // A signed-in request rejected as unauthorized: renew the session once and replay the request.
    if (status === 401 && !isAuthRequest(url) && !error.config?._retriedAfterRenewal && localStorage.getItem('bakery_token')) {
      const renewedToken = await renewSession();
      if (renewedToken) {
        error.config._retriedAfterRenewal = true;
        error.config.headers.Authorization = `Bearer ${renewedToken}`;
        return axiosInstance(error.config);
      }
    }

    // Attach normalized error properties
    error.userMessage = getErrorMessage(error);
    error.fieldErrors = getFieldErrors(error);
    error.isNetworkError = Boolean(!error.response && error.request) || error.code === 'ERR_NETWORK';

    // Only clear session on 401 from protected API routes (excluding auth endpoints & public browsing)
    const isPublicRoute =
      url.includes('/api/auth/') ||
      url.includes('/api/products') ||
      url.includes('/api/categories');

    if (status === 401 && !isPublicRoute && localStorage.getItem('bakery_token')) {
      console.warn('Protected resource returned 401 Unauthorized and the session could not be renewed. Clearing session.');
      endSession();
    }

    if (status === 403) {
      console.warn('Access denied (403):', error.response?.data);
    }

    return Promise.reject(error);
  }
);

export default axiosInstance;
export { API_BASE_URL, renewSession };