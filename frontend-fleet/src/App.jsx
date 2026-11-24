/** @module App */

import Dashboard from './pages/Dashboard';
import Login from './pages/Login';
import './App.css';

/** Pokazuje logowanie albo panel główny. */
export default function App() {
  const path = window.location.pathname;
  const token = localStorage.getItem('token');

  // Bez tokenu pokazuje logowanie
  if (path === '/login' || !token || token === 'undefined' || token === 'null') {
    return <Login />;
  }

  // Pokazuje panel główny
  return <Dashboard />;
}
