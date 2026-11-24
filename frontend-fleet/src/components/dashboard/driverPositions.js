/** @module components/dashboard/driverPositions */

import { useEffect, useState } from 'react';

/**
 * Zwraca opis fazy przejazdu z bieżącym zdarzeniem.
 *
 * @param position pozycja kierowcy
 * @returns nazwa etapu przejazdu
 */
export const getPhaseLabel = (position) => {
    const label = {
        DO_CELU: 'W drodze do celu',
        CZEKA_NA_LADOWARKE: `Czeka na ładowarkę: ${position.stationName}`,
        LADOWANIE: `Ładowanie: ${position.stationName}`,
        NA_MIEJSCU: 'Na miejscu',
        POWROT: 'Powrót do bazy',
        W_BAZIE: 'W bazie, oczekuje na zwrot auta'
    }[position.phase];
    // Dopisuje zdarzenie do opisu
    return position.note ? `${label} (${position.note})` : label;
};

/**
 * Pobiera pozycje kierowców co 5 s.
 *
 * @returns pozycje kierowców w trasie
 */
export function useDriverPositions() {
    const [positions, setPositions] = useState([]);

    useEffect(() => {
        /** Pobiera pozycje kierowców z serwera. */
        const fetchPositions = async () => {
            try {
                const response = await fetch('/api/routes/positions', {
                    headers: { Authorization: `Bearer ${localStorage.getItem('token')}` }
                });
                if (response.ok) setPositions(await response.json());
            } catch (err) {
                console.error(err);
            }
        };
        fetchPositions();
        const intervalId = setInterval(fetchPositions, 5000);
        return () => clearInterval(intervalId);
    }, []);

    return positions;
}
