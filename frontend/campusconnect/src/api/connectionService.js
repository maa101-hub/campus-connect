import api from './axios';

const connectionService = {
  // Send a connection request
  sendRequest: async (receiverId) => {
    try {
      const response = await api.post('/api/connections/request', { receiverId });
      return response.data;
    } catch (error) {
      throw error.response?.data || error.message;
    }
  },

  // Accept a connection request
  acceptRequest: async (connectionId) => {
    try {
      const response = await api.post(`/api/connections/${connectionId}/accept`);
      return response.data;
    } catch (error) {
      throw error.response?.data || error.message;
    }
  },

  // Reject a connection request
  rejectRequest: async (connectionId) => {
    try {
      const response = await api.post(`/api/connections/${connectionId}/reject`);
      return response.data;
    } catch (error) {
      throw error.response?.data || error.message;
    }
  },

  // Get pending requests for user
  getPendingRequests: async () => {
    try {
      const response = await api.get('/api/connections/pending');
      return response.data;
    } catch (error) {
      throw error.response?.data || error.message;
    }
  },

  // Get connected friend IDs
  getFriends: async () => {
    try {
      const response = await api.get('/api/connections/friends');
      return response.data;
    } catch (error) {
      throw error.response?.data || error.message;
    }
  },

  // Get connection status between two users
  getStatus: async (userId2) => {
    try {
      const response = await api.get(`/api/connections/status?userId2=${userId2}`);
      return response.data;
    } catch (error) {
      throw error.response?.data || error.message;
    }
  },
};

export default connectionService;
