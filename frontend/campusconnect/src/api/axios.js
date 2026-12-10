import axios from 'axios';

const configuredApiBaseUrl = import.meta.env.VITE_API_BASE_URL?.trim();

// Local development talks directly to the gateway. Production uses the same
// origin so Nginx can proxy /api and /ws without exposing internal ports.
export const API_BASE_URL = (
  configuredApiBaseUrl || (import.meta.env.DEV ? 'http://localhost:8095' : '')
).replace(/\/+$/, '');

export const resolveApiUrl = (resourcePath) => {
  if (!resourcePath) return '';
  if (/^https?:\/\//i.test(resourcePath)) return resourcePath;
  return `${API_BASE_URL}${resourcePath.startsWith('/') ? resourcePath : `/${resourcePath}`}`;
};

const api = axios.create({
  baseURL: API_BASE_URL,
  withCredentials: true,
  headers: {
    'Content-Type': 'application/json',
  },
});

// Interceptor for handling tokens on requests
api.interceptors.request.use((config) => {
  return config;
});

// Interceptor for handling 401 Unauthorized responses (JWT Expiration)
api.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response && error.response.status === 401) {
      // Clear token and user data
      localStorage.removeItem('user');
      
      // Redirect to login page if we aren't already there
      if (window.location.pathname !== '/login' && window.location.pathname !== '/') {
        window.location.href = '/login?expired=true';
      }
    }
    return Promise.reject(error);
  }
);

export default api;
