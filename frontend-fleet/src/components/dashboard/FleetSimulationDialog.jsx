import { useCallback, useEffect, useState } from 'react';
import {
    Alert, Box, Button, Dialog, DialogActions, DialogContent, DialogTitle, LinearProgress, ToggleButton,
    ToggleButtonGroup, Typography
} from '@mui/material';
import PlayArrowIcon from '@mui/icons-material/PlayArrow';

/** Dostępne długości symulacji w dniach. */
const DAY_OPTIONS = [7, 30, 90, 180];

/** Odstęp odpytywania stanu symulacji [ms]. */
const POLL_MS = 2000;

/**
 * Zwraca nagłówek z tokenem.
 *
 * @returns {object} nagłówki zapytania
 */
const authHeaders = () => ({ Authorization: `Bearer ${localStorage.getItem('token')}` });

/**
 * Okno uruchamiania symulacji floty z postępem.
 *
 * @param {object} props właściwości
 * @param {boolean} props.open czy okno jest otwarte
 * @param {Function} props.onClose zamyka okno
 * @param {Function} props.onFinished wywoływane po zakończeniu symulacji
 * @returns {JSX.Element} okno symulacji
 */
export default function FleetSimulationDialog({ open, onClose, onFinished }) {
    const [days, setDays] = useState(180);
    const [status, setStatus] = useState(null);
    const [settings, setSettings] = useState(null);
    const [error, setError] = useState('');

    // Pobiera stan symulacji
    const fetchStatus = useCallback(async () => {
        try {
            const response = await fetch('/api/simulation/fleet', { headers: authHeaders() });
            if (response.ok) setStatus(await response.json());
        } catch (err) {
            console.error(err);
        }
    }, []);

    // Pobiera stan i parametry po otwarciu okna
    useEffect(() => {
        if (!open) return;
        // eslint-disable-next-line react-hooks/set-state-in-effect
        fetchStatus();
        fetch('/api/simulation/fleet/settings', { headers: authHeaders() })
            .then((response) => (response.ok ? response.json() : null))
            .then((data) => data && setSettings(data))
            .catch((err) => console.error(err));
    }, [open, fetchStatus]);

    // Odpytuje stan w trakcie symulacji, po zakończeniu odświeża statystyki
    useEffect(() => {
        if (!status?.running) return undefined;
        const timer = setInterval(async () => {
            try {
                const response = await fetch('/api/simulation/fleet', { headers: authHeaders() });
                if (!response.ok) return;
                const next = await response.json();
                setStatus(next);
                if (!next.running) onFinished();
            } catch (err) {
                console.error(err);
            }
        }, POLL_MS);
        return () => clearInterval(timer);
    }, [status?.running, onFinished]);

    // Uruchamia symulację
    const handleStart = async () => {
        setError('');
        const response = await fetch('/api/simulation/fleet', {
            method: 'POST',
            headers: { ...authHeaders(), 'Content-Type': 'application/json' },
            body: JSON.stringify({ days }),
        });
        if (response.ok) {
            setStatus(await response.json());
        } else {
            setError(await response.text());
        }
    };

    const running = status?.running;
    const finished = status && !status.running && status.finishedAt;

    return (
        <Dialog open={open} onClose={onClose} maxWidth="sm" fullWidth>
            <DialogTitle>Symulacja pracy floty</DialogTitle>
            <DialogContent>
                {!running && (
                    <>
                        <Typography variant="body2" gutterBottom>
                            Symulacja przeprowadza pracę firmy przez wybrany okres, kończąc na wczorajszym dniu. Zlecenia trafiają
                            do losowych adresów na Śląsku, a kierowcy, auta, trasy, ładowanie i koszty są liczone tym samym kodem
                            co w aplikacji.
                        </Typography>
                        {settings && (
                            <Typography variant="body2" color="text.secondary" gutterBottom>
                                Zlecenia na bazę: {settings.weekdayOrdersMin}–{settings.weekdayOrdersMax} w dni robocze,{' '}
                                {settings.saturdayOrdersMin}–{settings.saturdayOrdersMax} w soboty, w niedziele brak. Zmiana kierowcy{' '}
                                {settings.shiftMinHours}–{settings.shiftMaxHours} h od {settings.shiftStartHour}:00. Postój u klienta:{' '}
                                {settings.destinationStopMinutes} min. Zdjęcia odbioru i zwrotu dla tras z ostatnich {settings.photoDays} dni.
                                Pula adresów: {settings.addressPoolSize}. Losowo powstają też usterki, zgłoszenia SOS, wiadomości
                                menedżera i zadania podłączenia aut do ładowarki.
                            </Typography>
                        )}
                        <Alert severity="warning" sx={{ my: 2 }}>
                            Uruchomienie usuwa wszystkie obecne trasy, zgłoszenia, powiadomienia i zadania ładowania. Wynik symulacji
                            staje się danymi systemu.
                        </Alert>
                        <Box sx={{ display: 'flex', alignItems: 'center', gap: 2 }}>
                            <Typography variant="body2">Okres:</Typography>
                            <ToggleButtonGroup size="small" exclusive value={days} onChange={(_, value) => value && setDays(value)}>
                                {DAY_OPTIONS.map((option) => <ToggleButton key={option} value={option}>{option} dni</ToggleButton>)}
                            </ToggleButtonGroup>
                        </Box>
                    </>
                )}

                {running && (
                    <Box sx={{ my: 2 }}>
                        <Typography variant="body2" gutterBottom>{status.phase} · {status.progressPercent}%</Typography>
                        <LinearProgress variant="determinate" value={status.progressPercent} sx={{ height: 8, borderRadius: 4, mb: 1 }} />
                        <Typography variant="body2" color="text.secondary">
                            Okres {status.from} – {status.to}. Zlecenia: {status.ordersCreated}, zrealizowane trasy: {status.routesFinished}.
                        </Typography>
                    </Box>
                )}

                {finished && (
                    <Alert severity={status.error ? 'error' : 'success'} sx={{ mt: 2 }}>
                        {status.error
                            ? `Symulacja przerwana: ${status.error}`
                            : `Zakończono symulację ${status.from} – ${status.to}: ${status.ordersCreated} zleceń, ${status.routesFinished} zrealizowanych tras, `
                              + `${status.ordersNotServed} niezrealizowanych do końca okresu, ${status.ordersInfeasible} niewykonalnych.`}
                    </Alert>
                )}
                {error && <Alert severity="error" sx={{ mt: 2 }}>{error}</Alert>}
            </DialogContent>
            <DialogActions>
                <Button onClick={onClose}>{running ? 'Zamknij (symulacja trwa w tle)' : 'Zamknij'}</Button>
                {!running && (
                    <Button variant="contained" color="warning" startIcon={<PlayArrowIcon />} onClick={handleStart}>
                        Uruchom symulację
                    </Button>
                )}
            </DialogActions>
        </Dialog>
    );
}
