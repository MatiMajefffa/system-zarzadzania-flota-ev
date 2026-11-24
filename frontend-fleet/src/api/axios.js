/** @module api/axios */

import axios from 'axios';

// Klient HTTP z adresem API
const api = axios.create({
    baseURL: 'http://localhost:8080/api',
});

// Dodaje token JWT do każdego zapytania
api.interceptors.request.use(
    (config) => {
        const token = localStorage.getItem('jwtToken');
        if (token) {
            config.headers.Authorization = `Bearer ${token}`;
        }
        return config;
    },
    (error) => Promise.reject(error)
);

export default api;