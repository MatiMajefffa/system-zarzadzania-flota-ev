// Wspólne formatowanie czasu i postojów ładowania dla panelu menedżera i kierowcy

export const formatMinutes = (minutes) => {
    if (minutes == null || Number.isNaN(minutes)) return '?';
    const total = Math.ceil(minutes);
    const hours = Math.floor(total / 60);
    const rest = total % 60;
    return hours > 0 ? `${hours} h ${String(rest).padStart(2, '0')} min` : `${rest} min`;
};

export const formatPln = (value) =>
    value == null ? '?' : `${value.toLocaleString('pl-PL', { minimumFractionDigits: 2, maximumFractionDigits: 2 })} zł`;

// Np. "przyjazd z 18%, ładowanie do 64% (21.3 kWh, 80 kW, ok. 18 min, 2,40 zł/kWh = 51,12 zł)"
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

export const formatClock = (dateTime) =>
    new Date(dateTime).toLocaleTimeString('pl-PL', { hour: '2-digit', minute: '2-digit' });

export const formatSoc = (position) =>
    position?.socPercent != null ? `Bateria: ${Math.round(position.socPercent)}%` : null;

const STEP_LABELS = {
    DRIVE: 'Jazda', WAIT: 'Oczekiwanie na ładowarkę', CHARGE: 'Ładowanie', AT_DESTINATION: 'Pobyt w celu', RETURN: 'Powrót do bazy'
};

// Etap z osi czasu symulacji, np. "Ładowanie: Lidl Częstochowa, 6 min, bateria 41% → 62%"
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

// Szacowany czas dojazdu z symulowanej pozycji: do celu albo, w drodze powrotnej, do bazy
export const formatEta = (position) => {
    if (!position?.eta) return null;
    const target = position.phase === 'POWROT' ? 'Powrót do bazy' : 'Dojazd do celu';
    return `${target} ok. ${formatClock(position.eta)}`;
};
