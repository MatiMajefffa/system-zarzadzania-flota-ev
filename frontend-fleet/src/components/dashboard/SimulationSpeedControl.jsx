import { useEffect, useState } from 'react';
import { MenuItem, TextField, Tooltip } from '@mui/material';

// Przyspieszenie symulacji przejazdów: 1 = czas rzeczywisty, 60 = godzina jazdy w minutę
const SPEEDS = [1, 10, 30, 60, 120, 300];

const authHeaders = () => ({ Authorization: `Bearer ${localStorage.getItem('token')}` });

export default function SimulationSpeedControl() {
    const [speed, setSpeed] = useState('');
    const [saving, setSaving] = useState(false);

    useEffect(() => {
        fetch('/api/simulation/speed', { headers: authHeaders() })
            .then((response) => (response.ok ? response.json() : null))
            .then((data) => data && setSpeed(data.speed))
            .catch((err) => console.error(err));
    }, []);

    const handleChange = async (event) => {
        const value = Number(event.target.value);
        setSaving(true);
        try {
            const response = await fetch('/api/simulation/speed', {
                method: 'PUT',
                headers: { ...authHeaders(), 'Content-Type': 'application/json' },
                body: JSON.stringify({ speed: value })
            });
            if (response.ok) setSpeed((await response.json()).speed);
        } catch (err) {
            console.error(err);
        } finally {
            setSaving(false);
        }
    };

    // Wartość spoza listy (np. ustawiona w konfiguracji) też musi dać się wyświetlić
    const options = speed !== '' && !SPEEDS.includes(speed) ? [...SPEEDS, speed].sort((a, b) => a - b) : SPEEDS;

    return (
        <Tooltip title="Ile razy symulacja przejazdów biegnie szybciej niż czas rzeczywisty. Zmiana działa od razu, także dla tras w trakcie.">
            <TextField
                select size="small" label="Przyspieszenie symulacji" value={speed} onChange={handleChange}
                disabled={saving || speed === ''} sx={{ minWidth: 200, backgroundColor: 'background.paper' }}
            >
                {options.map((value) => (
                    <MenuItem key={value} value={value}>{value === 1 ? '1× (czas rzeczywisty)' : `${value}×`}</MenuItem>
                ))}
            </TextField>
        </Tooltip>
    );
}
