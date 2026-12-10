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
      }
    } catch (err) {
      set({ user: null, isAuthenticated: false });
      console.error('Failed to fetch user profile:', err);
    }
  },

  login: async (credentials) => {
    set({ isLoading: true, error: null });
    try {
      const response = await authService.login(credentials);
      if (response.success) {
        set({ token: null, isAuthenticated: true, isLoading: false });
        // Fetch user profile immediately after login
        await get().fetchUser();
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
        set({ isLoading: false });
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

  logout: async () => {
    try {
      await authService.logout();
    } catch (err) {
      console.error('Logout request failed:', err);
    } finally {
      set({ user: null, token: null, isAuthenticated: false, authChecked: true });
    }
  },

  verifyOtp: async (email, otp) => {
    set({ isLoading: true, error: null });
    try {
      const response = await authService.verifyOtp(email, otp);
      if (response.success) {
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
