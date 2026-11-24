/** @module components/dashboard/routeFormat */


/**
 * Zamienia minuty na tekst "1 h 05 min".
 *
 * @param minutes liczba minut
 * @returns tekst z godzinami i minutami
 */
export const formatMinutes = (minutes) => {
    if (minutes == null || Number.isNaN(minutes)) return '?';
    const total = Math.ceil(minutes);
    const hours = Math.floor(total / 60);
    const rest = total % 60;
    return hours > 0 ? `${hours} h ${String(rest).padStart(2, '0')} min` : `${rest} min`;
};

/**
 * Zamienia kwotę na tekst w złotych.
 *
 * @param value kwota w zł
 * @returns tekst kwoty albo „?”
 */
export const formatPln = (value) =>
    value == null ? '?' : `${value.toLocaleString('pl-PL', { minimumFractionDigits: 2, maximumFractionDigits: 2 })} zł`;

/**
 * Zwraca opis postoju: poziom baterii, kWh, moc, czas i koszt.
 *
 * @param stop postój na ładowanie
 * @returns opis postoju
 */
export const formatChargingStop = (stop) => {
    const details = [`${stop.chargeKWh.toFixed(1)} kWh`];
    if (stop.chargingPowerKW) details.push(`${Math.round(stop.chargingPowerKW)} kW`);
    details.push(`ok. ${Math.ceil(stop.chargingMinutes)} min`);
    if (stop.costPln != null) details.push(`${stop.pricePerKWh.toFixed(2)} zł/kWh = ${formatPln(stop.costPln)}`);

    const soc = stop.targetSocPercent != null
        ? `przyjazd z ${Math.round(stop.arrivalSocPercent)}%, ładowanie do ${Math.round(stop.targetSocPercent)}% `
        : '';
    return `${soc}(${details.join(', ')})`;
};

/**
 * Zwraca godzinę w formacie HH:MM.
 *
 * @param dateTime data i godzina
 * @returns godzina HH:MM
 */
export const formatClock = (dateTime) =>
    new Date(dateTime).toLocaleTimeString('pl-PL', { hour: '2-digit', minute: '2-digit' });

/**
 * Zwraca opis poziomu baterii.
 *
 * @param position pozycja kierowcy
 * @returns opis baterii albo null
 */
export const formatSoc = (position) =>
    position?.socPercent != null ? `Bateria: ${Math.round(position.socPercent)}%` : null;

// Nazwy etapów przejazdu
const STEP_LABELS = {
    DRIVE: 'Jazda', WAIT: 'Oczekiwanie na ładowarkę', CHARGE: 'Ładowanie', AT_DESTINATION: 'Pobyt w celu', RETURN: 'Powrót do bazy'
};

/**
 * Zwraca opis etapu przejazdu.
 *
 * @param step krok osi czasu
 * @returns opis kroku
 */
export const formatTimelineStep = (step) => {
    const parts = [step.stationName ? `${STEP_LABELS[step.type]}: ${step.stationName}` : STEP_LABELS[step.type]];
    if (step.distanceKm > 0) parts.push(`${step.distanceKm.toFixed(1)} km`);
    parts.push(step.durationMinutes != null ? formatMinutes(step.durationMinutes) : 'do zgłoszenia dojazdu');
    if (Math.round(step.startSocPercent) !== Math.round(step.endSocPercent)) {
        parts.push(`bateria ${Math.round(step.startSocPercent)}% → ${Math.round(step.endSocPercent)}%`);
    }
    if (step.note && step.type !== 'WAIT') parts.push(step.note);
    return parts.join(', ');
};

/**
 * Zwraca opis szacowanej godziny dojazdu do celu albo do bazy.
 *
 * @param position pozycja kierowcy
 * @returns opis godziny dojazdu albo null
 */
export const formatEta = (position) => {
    if (!position?.eta) return null;
    const target = position.phase === 'POWROT' ? 'Powrót do bazy' : 'Dojazd do celu';
    return `${target} ok. ${formatClock(position.eta)}`;
};
