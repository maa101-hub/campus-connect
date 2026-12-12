import { create } from 'zustand';
import authService from '../api/authService';
import userService from '../api/userService';

const useAuthStore = create((set, get) => ({
  user: null,
  token: null,
  isAuthenticated: false,
  authChecked: false,
  isLoading: false,
  error: null,

  setLoading: (loading) => set({ isLoading: loading }),
  setError: (error) => set({ error }),

  // Fetch the logged-in user's profile from /api/user/me
  fetchUser: async () => {
    try {
      const response = await userService.getMe();
      if (response.success) {
        set({ user: response.data, isAuthenticated: true });
        return true;
      }
      set({ user: null, isAuthenticated: false });
      return false;
    } catch (err) {
      set({ user: null, isAuthenticated: false });
      const status = err?.status
        ?? (typeof err === 'string' && /status code (401|403)/i.test(err)
          ? Number(err.match(/status code (401|403)/i)[1])
          : undefined);
      if (status !== 401 && status !== 403) {
        console.error('Failed to fetch user profile:', err);
      }
      return false;
    }
  },

  login: async (credentials) => {
    set({ isLoading: true, error: null });
    try {
      const response = await authService.login(credentials);
      if (response.success) {
        // Do not treat the login response alone as an authenticated session.
        // The profile request proves that the HttpOnly cookie was stored and
        // is being sent back to the API.
        const profileLoaded = await get().fetchUser();
        if (!profileLoaded) {
          set({ token: null, isAuthenticated: false, isLoading: false });
          return {
            success: false,
            message: 'Login session could not be established. Please try again.'
          };
        }
        set({ token: null, isAuthenticated: true, isLoading: false });
        return { success: true };
      }
      set({ isLoading: false });
      return { success: false, message: response.message };
    } catch (error) {
      const message = typeof error === 'string' ? error : error.message || 'Login failed';
      set({ error: message, isLoading: false });
      return { success: false, message };
    }
  },

  signup: async (userData) => {
    set({ isLoading: true, error: null });
    try {
      const response = await authService.signup(userData);
      if (response.success) {
        // Signup only creates a pending OTP record. The user is created after
        // the OTP is verified, so there is no session or profile to fetch yet.
        set({ token: null, isAuthenticated: false, isLoading: false });
        return { success: true };
      }
      set({ isLoading: false, error: response.message });
      return { success: false, message: response.message };
    } catch (error) {
      const message = typeof error === 'string' ? error : error.message || 'Signup failed';
      set({ error: message, isLoading: false });
      return { success: false, message };
    }
  },

  verifyOtp: async (email, otp) => {
    set({ isLoading: true, error: null });
    try {
      const response = await authService.verifyOtp(email, otp);
      if (response.success) {
        // OTP verification creates the account, but does not issue a JWT.
        set({ isLoading: false });
        return { success: true };
      }
      set({ isLoading: false, error: response.message });
      return { success: false, message: response.message };
    } catch (error) {
      const message = typeof error === 'string' ? error : error.message || 'Verification failed';
      set({ error: message, isLoading: false });
      return { success: false, message };
    }
  },

  logout: async () => {
    try {
      await authService.logout();
    } catch (err) {
      console.error('Logout request failed:', err);
    } finally {
      set({ user: null, token: null, isAuthenticated: false, authChecked: true });
    }
  },

  checkAuth: async () => {
    // Remove legacy bearer tokens from the pre-cookie authentication flow.
    localStorage.removeItem('token');
    set({ isLoading: true, authChecked: false });
    await get().fetchUser();
    set({ isLoading: false, authChecked: true });
  },

  updateUser: (userData) => {
    set({ user: { ...get().user, ...userData } });
  }
}));

export default useAuthStore;
