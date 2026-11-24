/** @module components/dashboard/BaseChargingPanel */

import { useCallback, useEffect, useState } from 'react';
import {
    Alert, Box, Button, Chip, Dialog, DialogActions, DialogContent, DialogTitle, MenuItem, Paper,
    Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Typography
} from '@mui/material';
import EvStationIcon from '@mui/icons-material/EvStation';

/**
 * Zwraca nagłówki z tokenem.
 *
 * @returns nagłówki HTTP z tokenem JWT
 */
const authHeaders = () => ({ Authorization: `Bearer ${localStorage.getItem('token')}`, 'Content-Type': 'application/json' });

/**
 * Zwraca godzinę w formacie HH:MM.
 *
 * @param value data i godzina
 * @returns godzina HH:MM
 */
const formatTime = (value) => new Date(value).toLocaleTimeString('pl-PL', { hour: '2-digit', minute: '2-digit' });

/**
 * Zwraca imię i nazwisko kierowcy.
 *
 * @param driver kierowca
 * @returns imię i nazwisko albo e-mail
 */
const getDriverName = (driver) => (driver.firstName ? `${driver.firstName} ${driver.lastName}` : driver.email);

/**
 * Panel ładowarek w bazach: ładowanie, kolejka i zlecanie podłączenia.
 *
 * @param props właściwości komponentu
 * @param props.drivers kierowcy
 * @param props.activeRoutes aktywne zlecenia
 * @param props.onChanged wywoływana po zmianie stanu ładowarek
 */
export default function BaseChargingPanel({ drivers = [], activeRoutes = [], onChanged }) {
    const [bases, setBases] = useState([]);
    const [feedback, setFeedback] = useState({ text: '', type: 'info' });
    const [assignTarget, setAssignTarget] = useState(null);
    const [selectedDriver, setSelectedDriver] = useState('');

    /**
     * Pobiera stan ładowarek.
     *
     * @returns stan ładowarek albo null
     */
    const loadStatus = useCallback(async () => {
        try {
            const response = await fetch('/api/base-charging/status', { headers: authHeaders() });
            return response.ok ? await response.json() : null;
        } catch (err) {
            console.error(err);
            return null;
        }
    }, []);

    /** Odświeża stan ładowarek. */
    const refresh = useCallback(async () => {
        const data = await loadStatus();
        if (data) setBases(data);
    }, [loadStatus]);

    // Odświeża stan ładowarek co 10 s
    useEffect(() => {
        let active = true;
        const update = () => loadStatus().then((data) => { if (active && data) setBases(data); });
        update();
        const intervalId = setInterval(update, 10000);
        return () => { active = false; clearInterval(intervalId); };
    }, [loadStatus]);

    /**
     * Wysyła akcję i pokazuje wynik.
     *
     * @param url adres API
     * @param body treść zapytania
     * @param successText komunikat po sukcesie
     * @returns true, jeśli się udało
     */
    const post = async (url, body, successText) => {
        try {
            const response = await fetch(url, { method: 'POST', headers: authHeaders(), body: body ? JSON.stringify(body) : undefined });
            const data = await response.json().catch(() => null);
            setFeedback(response.ok
                ? { text: successText, type: 'success' }
                : { text: data?.message || 'Nie udało się wykonać operacji.', type: 'error' });
            refresh();
            onChanged?.();
            return response.ok;
        } catch (err) {
            console.error(err);
            setFeedback({ text: 'Błąd połączenia z serwerem.', type: 'error' });
            return false;
        }
    };

    // Kierowcy z aktywną trasą
    const busyDriverIds = new Set(activeRoutes.map((route) => String(route.employeeId)));
    // Kierowcy z bazy wybranego pojazdu
    const baseDrivers = assignTarget
        ? drivers.filter((driver) => Number(driver.baseId) === Number(assignTarget.base.baseId))
        : [];

    /** Zleca podłączenie wybranemu kierowcy. */
    const handleAssign = async () => {
        const ok = await post('/api/base-charging/tasks',
            { vehicleId: assignTarget.vehicle.vehicleId, employeeId: String(selectedDriver) },
            `Zlecono podłączenie ${assignTarget.vehicle.registrationNumber} do ładowarki.`);
        if (ok) {
            setAssignTarget(null);
            setSelectedDriver('');
        }
    };

    return (
        <Paper sx={{ p: 2 }}>
            <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, mb: 1 }}>
                <EvStationIcon color="primary" />
                <Typography variant="h6">Ładowarki w bazach</Typography>
            </Box>
            <Typography variant="body2" color="text.secondary" gutterBottom>
                Auto wracające z baterią poniżej 80% od razu się ładuje, jeśli w bazie jest wolne stanowisko. Gdy wszystkie są zajęte,
                czeka w kolejce i nie jest brane pod uwagę przy planowaniu tras, dopóki kierowca go nie podłączy.
            </Typography>
            {feedback.text && <Alert severity={feedback.type} sx={{ mb: 1 }} onClose={() => setFeedback({ text: '' })}>{feedback.text}</Alert>}

            {/* Tabela ładowarek w bazach */}
            <TableContainer>
                <Table size="small">
                    <TableHead>
                        <TableRow>
                            <TableCell><strong>Baza</strong></TableCell>
                            <TableCell><strong>Stanowiska</strong></TableCell>
                            <TableCell><strong>Ładują się</strong></TableCell>
                            <TableCell><strong>Kolejka</strong></TableCell>
                        </TableRow>
                    </TableHead>
                    <TableBody>
                        {bases.map((base) => (
                            <TableRow key={base.baseId}>
                                <TableCell>{base.baseName}</TableCell>
                                <TableCell sx={{ whiteSpace: 'nowrap' }}>
                                    <Chip
                                        size="small"
                                        color={base.freeChargers > 0 ? 'success' : 'warning'}
                                        label={`wolne ${base.freeChargers}/${base.chargerCount}`}
                                    />
                                    <Typography variant="caption" color="text.secondary" display="block">{base.chargerPowerKW} kW</Typography>
                                </TableCell>
                                <TableCell>
                                    {base.charging.length === 0 ? '—' : base.charging.map((vehicle) => (
                                        <Typography key={vehicle.vehicleId} variant="body2">
                                            {vehicle.registrationNumber}: {vehicle.stateOfCharge}%
                                            {vehicle.chargingEndsAt && `, do ${formatTime(vehicle.chargingEndsAt)}`}
                                        </Typography>
                                    ))}
                                </TableCell>
                                <TableCell>
                                    {base.queue.length === 0 ? '—' : base.queue.map((vehicle, index) => (
                                        <Box key={vehicle.vehicleId} sx={{ display: 'flex', alignItems: 'center', gap: 1, flexWrap: 'wrap', mb: 0.5 }}>
                                            <Typography variant="body2">
                                                {index + 1}. {vehicle.registrationNumber}: {vehicle.stateOfCharge}%
                                                {vehicle.queuedAt && `, czeka od ${formatTime(vehicle.queuedAt)}`}
                                            </Typography>
                                            {vehicle.taskId ? (
                                                <>
                                                    <Chip size="small" color="info" label={`Zlecono: ${vehicle.taskDriverName}`} />
                                                    <Button size="small" color="error"
                                                            onClick={() => post(`/api/base-charging/tasks/${vehicle.taskId}/cancel`, null, 'Anulowano zlecenie podłączenia.')}>
                                                        Anuluj
                                                    </Button>
                                                </>
                                            ) : (
                                                <Button size="small" variant="outlined" onClick={() => setAssignTarget({ base, vehicle })}>
                                                    Zleć podłączenie
                                                </Button>
                                            )}
                                        </Box>
                                    ))}
                                </TableCell>
                            </TableRow>
                        ))}
                    </TableBody>
                </Table>
            </TableContainer>

            {/* Okno wyboru kierowcy do podłączenia */}
            <Dialog open={Boolean(assignTarget)} onClose={() => setAssignTarget(null)} maxWidth="xs" fullWidth>
                {assignTarget && (
                    <>
                        <DialogTitle>Podłączenie {assignTarget.vehicle.registrationNumber} do ładowarki</DialogTitle>
                        <DialogContent>
                            <Typography variant="body2" gutterBottom>
                                {assignTarget.base.baseName}: wolne stanowiska {assignTarget.base.freeChargers}/{assignTarget.base.chargerCount}.
                                {assignTarget.base.freeChargers === 0 && ' Kierowca podłączy auto, gdy stanowisko się zwolni.'}
                            </Typography>
                            <TextField
                                select fullWidth size="small" sx={{ mt: 1 }} label="Kierowca z tej bazy"
                                value={selectedDriver} onChange={(e) => setSelectedDriver(e.target.value)}
                            >
                                {baseDrivers.length === 0 && <MenuItem disabled value="">Brak kierowców w tej bazie</MenuItem>}
                                {baseDrivers.map((driver) => {
                                    const busy = busyDriverIds.has(String(driver.id));
                                    return (
                                        <MenuItem key={driver.id} value={driver.id} disabled={busy}>
                                            {getDriverName(driver)}{busy && ' (ma aktywne zlecenie)'}
                                        </MenuItem>
                                    );
                                })}
                            </TextField>
                        </DialogContent>
                        <DialogActions>
                            <Button onClick={() => setAssignTarget(null)}>Anuluj</Button>
                            <Button variant="contained" disabled={!selectedDriver} onClick={handleAssign}>Zleć</Button>
                        </DialogActions>
                    </>
                )}
            </Dialog>
        </Paper>
    );
}
