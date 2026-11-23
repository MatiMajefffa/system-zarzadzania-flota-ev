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

// Szacowany czas dojazdu z symulowanej pozycji: do celu albo, w drodze powrotnej, do bazy
export const formatEta = (position) => {
    if (!position?.eta) return null;
    const target = position.phase === 'POWROT' ? 'Powrót do bazy' : 'Dojazd do celu';
    return `${target} ok. ${formatClock(position.eta)}`;
};
