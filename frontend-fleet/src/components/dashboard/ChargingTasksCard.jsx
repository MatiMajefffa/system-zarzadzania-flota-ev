/** @module components/dashboard/ChargingTasksCard */

import { useCallback, useEffect, useState } from 'react';
import { Alert, Box, Button, Paper, Typography } from '@mui/material';
import EvStationIcon from '@mui/icons-material/EvStation';

/**
 * Zwraca nagłówek z tokenem.
 *
 * @returns nagłówki HTTP z tokenem JWT
 */
const authHeaders = () => ({ Authorization: `Bearer ${localStorage.getItem('token')}` });

/** Karta zadań podłączenia pojazdu do ładowarki dla kierowcy. */
export default function ChargingTasksCard() {
    const [tasks, setTasks] = useState([]);
    const [feedback, setFeedback] = useState({ text: '', type: 'info' });

    /**
     * Pobiera zadania kierowcy.
     *
     * @returns zadania kierowcy albo null
     */
    const loadTasks = useCallback(async () => {
        try {
            const response = await fetch('/api/base-charging/tasks/mine', { headers: authHeaders() });
            return response.ok ? await response.json() : null;
        } catch (err) {
            console.error(err);
            return null;
        }
    }, []);

    // Odświeża zadania co 10 s
    useEffect(() => {
        let active = true;
        const update = () => loadTasks().then((data) => { if (active && data) setTasks(data); });
        update();
        const intervalId = setInterval(update, 10000);
        return () => { active = false; clearInterval(intervalId); };
    }, [loadTasks]);

    /**
     * Potwierdza podłączenie pojazdu.
     *
     * @param task zadanie podłączenia
     */
    const handleComplete = async (task) => {
        try {
            const response = await fetch(`/api/base-charging/tasks/${task.id}/complete`, { method: 'POST', headers: authHeaders() });
            const data = await response.json().catch(() => null);
            setFeedback(response.ok
                ? { text: `Pojazd ${task.vehicleRegistration} ładuje się. Dziękujemy!`, type: 'success' }
                : { text: data?.message || 'Nie udało się potwierdzić podłączenia.', type: 'error' });
        } catch (err) {
            console.error(err);
            setFeedback({ text: 'Błąd połączenia z serwerem.', type: 'error' });
        }
        const data = await loadTasks();
        if (data) setTasks(data);
    };

    // Ukrywa kartę, gdy nie ma zadań
    if (tasks.length === 0 && !feedback.text) {
        return null;
    }

    return (
        <Paper sx={{ p: 2, borderTop: '4px solid #ed6c02' }}>
            <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, mb: 1 }}>
                <EvStationIcon color="warning" />
                <Typography variant="h6">Podłączenie do ładowarki</Typography>
            </Box>
            {feedback.text && <Alert severity={feedback.type} sx={{ mb: 1 }} onClose={() => setFeedback({ text: '' })}>{feedback.text}</Alert>}
            {tasks.map((task) => (
                <Box key={task.id} sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 2, flexWrap: 'wrap', py: 1 }}>
                    <Typography variant="body2">
                        Podstaw pojazd <b>{task.vehicleRegistration}</b> pod ładowarkę w bazie <b>{task.baseName}</b> i podłącz go.
                    </Typography>
                    <Button variant="contained" color="warning" onClick={() => handleComplete(task)}>
                        Podłączono
                    </Button>
                </Box>
            ))}
        </Paper>
    );
}
