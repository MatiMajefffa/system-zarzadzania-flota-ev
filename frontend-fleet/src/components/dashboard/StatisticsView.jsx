import { useCallback, useEffect, useMemo, useState } from 'react';
import {
    Box, Typography, Paper, Alert, Tabs, Tab, ToggleButton, ToggleButtonGroup, TextField, Button, Grid,
    Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TableSortLabel,
    MenuItem, CircularProgress, Divider
} from '@mui/material';
import RefreshIcon from '@mui/icons-material/Refresh';
import ScienceIcon from '@mui/icons-material/Science';
import TrendingUpIcon from '@mui/icons-material/TrendingUp';
import TrendingDownIcon from '@mui/icons-material/TrendingDown';
import { formatPln } from './routeFormat';
import FleetSimulationDialog from './FleetSimulationDialog';

/**
 * Zwraca nagłówek z tokenem.
 *
 * @returns {object} nagłówki zapytania
 */
const authHeaders = () => ({ Authorization: `Bearer ${localStorage.getItem('token')}` });

/** Kolory serii na wykresach (paleta kategorialna, stała kolejność). */
const SERIES = { driver: '#257de0', energy: '#f47230', publicEnergy: '#00b894' };

/** Nazwy typów pojazdów. */
const VEHICLE_TYPE_LABELS = { OSOBOWY: 'Osobowy', MALY_DOSTAWCZAK: 'Mały dostawczy', DUZY_DOSTAWCZAK: 'Duży dostawczy' };

/** Nazwy statusów zleceń. */
const STATUS_LABELS = { ZLECONA: 'Oczekujące', W_TRAKCIE: 'W trakcie', ZAKONCZONA: 'Zakończone', ANULOWANA: 'Anulowane' };

/** Gotowe okresy raportu w dniach. */
const PRESETS = [7, 30, 90, 180];

/**
 * Zwraca datę w formacie RRRR-MM-DD (czas lokalny).
 *
 * @param {Date} date data
 * @returns {string} data w formacie ISO
 */
const isoDate = (date) => {
    const local = new Date(date.getTime() - date.getTimezoneOffset() * 60000);
    return local.toISOString().slice(0, 10);
};

/**
 * Zwraca okres kończący się dziś o podanej liczbie dni.
 *
 * @param {number} days liczba dni
 * @returns {{from: string, to: string}} okres
 */
const presetRange = (days) => {
    const to = new Date();
    const from = new Date();
    from.setDate(to.getDate() - days + 1);
    return { from: isoDate(from), to: isoDate(to) };
};

/**
 * Formatuje liczbę po polsku.
 *
 * @param {number|null} value liczba
 * @param {number} [digits=0] miejsca po przecinku
 * @returns {string} sformatowana liczba
 */
const num = (value, digits = 0) =>
    value == null ? '–' : value.toLocaleString('pl-PL', { minimumFractionDigits: digits, maximumFractionDigits: digits });

/**
 * Formatuje kwotę bez groszy.
 *
 * @param {number|null} value kwota w zł
 * @returns {string} kwota
 */
const pln0 = (value) => (value == null ? '–' : `${num(value)} zł`);

/**
 * Zwraca zmianę procentową względem poprzedniego okresu.
 *
 * @param {number} current wartość bieżąca
 * @param {number} previous wartość poprzednia
 * @returns {number|null} zmiana w %
 */
const changePercent = (current, previous) => (previous ? ((current - previous) / Math.abs(previous)) * 100 : null);

/**
 * Kafelek z jednym wskaźnikiem i zmianą względem poprzedniego okresu.
 *
 * @param {object} props właściwości
 * @param {string} props.label nazwa wskaźnika
 * @param {string} props.value wartość
 * @param {string} [props.hint] dopisek pod wartością
 * @param {number|null} [props.change] zmiana w %
 * @param {boolean} [props.lowerIsBetter] czy spadek jest dobry
 * @returns {JSX.Element} kafelek
 */
function StatTile({ label, value, hint, change, lowerIsBetter = false }) {
    const good = change != null && (lowerIsBetter ? change < 0 : change > 0);
    return (
        <Paper variant="outlined" sx={{ p: 2, height: '100%' }}>
            <Typography variant="body2" color="text.secondary">{label}</Typography>
            <Typography variant="h5" sx={{ fontWeight: 600, my: 0.5 }}>{value}</Typography>
            {hint && <Typography variant="caption" color="text.secondary" display="block">{hint}</Typography>}
            {change != null && Math.abs(change) >= 0.05 && (
                <Box sx={{ display: 'flex', alignItems: 'center', gap: 0.5, color: good ? 'success.main' : 'error.main' }}>
                    {change > 0 ? <TrendingUpIcon fontSize="small" /> : <TrendingDownIcon fontSize="small" />}
                    <Typography variant="caption">{change > 0 ? '+' : ''}{num(change, 1)}% vs poprzedni okres</Typography>
                </Box>
            )}
        </Paper>
    );
}

/**
 * Legenda wykresu.
 *
 * @param {object} props właściwości
 * @param {Array<{label: string, color: string, line?: boolean}>} props.items pozycje legendy
 * @returns {JSX.Element} legenda
 */
function Legend({ items }) {
    return (
        <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', mb: 1 }}>
            {items.map((item) => (
                <Box key={item.label} sx={{ display: 'flex', alignItems: 'center', gap: 0.75 }}>
                    <Box sx={{ width: 12, height: item.line ? 2 : 12, borderRadius: item.line ? 0 : '3px', bgcolor: item.color }} />
                    <Typography variant="caption" color="text.secondary">{item.label}</Typography>
                </Box>
            ))}
        </Box>
    );
}

/**
 * Wykres kosztów w czasie (słupki: kierowcy + energia).
 *
 * @param {object} props właściwości
 * @param {Array<object>} props.points wskaźniki w przedziałach czasu
 * @returns {JSX.Element} wykres
 */
function CostTimelineChart({ points }) {
    const [hover, setHover] = useState(null);
    const width = 760;
    const height = 260;
    const pad = { top: 12, right: 12, bottom: 28, left: 56 };
    const plotW = width - pad.left - pad.right;
    const plotH = height - pad.top - pad.bottom;
    const max = Math.max(1, ...points.map((p) => p.totalCostPln));
    const step = niceStep(max / 4);
    const top = Math.ceil(max / step) * step;
    const y = (value) => pad.top + plotH - (value / top) * plotH;
    const slot = plotW / Math.max(points.length, 1);
    const barW = Math.max(2, Math.min(36, slot - 2));
    const labelEvery = Math.ceil(points.length / 12);
    const ticks = Array.from({ length: Math.round(top / step) + 1 }, (_, i) => i * step);

    return (
        <Box sx={{ position: 'relative' }}>
            <Legend items={[
                { label: 'Koszt kierowców', color: SERIES.driver },
                { label: 'Koszt energii', color: SERIES.energy },
            ]} />
            <svg viewBox={`0 0 ${width} ${height}`} width="100%" role="img" aria-label="Koszty w czasie"
                onMouseLeave={() => setHover(null)}>
                {ticks.map((tick) => (
                    <g key={tick}>
                        <line x1={pad.left} x2={width - pad.right} y1={y(tick)} y2={y(tick)} stroke="#e6e6e6" />
                        <text x={pad.left - 6} y={y(tick) + 4} textAnchor="end" fontSize="11" fill="#666">{num(tick)}</text>
                    </g>
                ))}
                {points.map((p, i) => {
                    const x = pad.left + slot * i + (slot - barW) / 2;
                    const driverH = (p.driverCostPln / top) * plotH;
                    const energyH = (p.energyCostPln / top) * plotH;
                    const base = pad.top + plotH;
                    return (
                        <g key={p.start}>
                            {hover === i && <rect x={pad.left + slot * i} y={pad.top} width={slot} height={plotH} fill="#f2f2f2" />}
                            <rect x={x} y={base - driverH} width={barW} height={Math.max(0, driverH)} fill={SERIES.driver} />
                            <rect x={x} y={base - driverH - energyH} width={barW} height={Math.max(0, energyH - (energyH > 2 ? 2 : 0))}
                                fill={SERIES.energy} rx={energyH > 4 ? 2 : 0} />
                            {i % labelEvery === 0 && (
                                <text x={pad.left + slot * i + slot / 2} y={height - 8} textAnchor="middle" fontSize="11" fill="#666">{p.label}</text>
                            )}
                            <rect x={pad.left + slot * i} y={pad.top} width={slot} height={plotH} fill="transparent"
                                onMouseEnter={() => setHover(i)} />
                        </g>
                    );
                })}
                <line x1={pad.left} x2={width - pad.right} y1={pad.top + plotH} y2={pad.top + plotH} stroke="#999" />
            </svg>
            {hover != null && (
                <Paper elevation={3} sx={{
                    position: 'absolute', top: 30, p: 1, pointerEvents: 'none', minWidth: 170,
                    left: `${Math.min(70, ((hover + 0.5) / points.length) * 100)}%`
                }}>
                    <Typography variant="caption" display="block"><strong>{points[hover].label}</strong> · zleceń: {points[hover].orders}</Typography>
                    <Typography variant="caption" display="block">Kierowcy: {pln0(points[hover].driverCostPln)}</Typography>
                    <Typography variant="caption" display="block">Energia: {pln0(points[hover].energyCostPln)}</Typography>
                    <Typography variant="caption" display="block">Koszt razem: {pln0(points[hover].totalCostPln)}</Typography>
                    <Typography variant="caption" display="block">Dystans: {num(points[hover].distanceKm)} km</Typography>
                </Paper>
            )}
        </Box>
    );
}

/**
 * Zwraca "ładny" krok osi (1, 2, 5 × 10^n).
 *
 * @param {number} raw przybliżony krok
 * @returns {number} krok osi
 */
function niceStep(raw) {
    const power = 10 ** Math.floor(Math.log10(Math.max(raw, 1e-9)));
    const fraction = raw / power;
    return (fraction <= 1 ? 1 : fraction <= 2 ? 2 : fraction <= 5 ? 5 : 10) * power;
}

/**
 * Poziomy pasek struktury kosztów z legendą.
 *
 * @param {object} props właściwości
 * @param {object} props.totals sumy wskaźników
 * @returns {JSX.Element} pasek struktury kosztów
 */
function CostStructureBar({ totals }) {
    const parts = [
        { label: 'Kierowcy', value: totals.driverCostPln, color: SERIES.driver },
        { label: 'Energia z bazy', value: totals.depotCostPln, color: SERIES.energy },
        { label: 'Ładowanie publiczne', value: totals.publicCostPln, color: SERIES.publicEnergy },
    ];
    const total = parts.reduce((sum, part) => sum + part.value, 0);
    if (total <= 0) return <Typography variant="body2" color="text.secondary">Brak kosztów w okresie.</Typography>;
    return (
        <>
            <Box sx={{ display: 'flex', height: 22, gap: '2px', borderRadius: 1, overflow: 'hidden', mb: 1.5 }}>
                {parts.filter((part) => part.value > 0).map((part) => (
                    <Box key={part.label} title={`${part.label}: ${formatPln(part.value)}`}
                        sx={{ width: `${(part.value / total) * 100}%`, bgcolor: part.color }} />
                ))}
            </Box>
            {parts.map((part) => (
                <Box key={part.label} sx={{ display: 'flex', alignItems: 'center', gap: 1, mb: 0.5 }}>
                    <Box sx={{ width: 12, height: 12, borderRadius: '3px', bgcolor: part.color }} />
                    <Typography variant="body2" sx={{ flexGrow: 1 }}>{part.label}</Typography>
                    <Typography variant="body2" sx={{ fontWeight: 600 }}>{formatPln(part.value)}</Typography>
                    <Typography variant="body2" color="text.secondary" sx={{ width: 48, textAlign: 'right' }}>
                        {num((part.value / total) * 100)}%
                    </Typography>
                </Box>
            ))}
        </>
    );
}

/**
 * Tabela z sortowaniem po kliknięciu nagłówka.
 *
 * @param {object} props właściwości
 * @param {Array<{key: string, label: string, value: Function, render?: Function, align?: string}>} props.columns kolumny
 * @param {Array<object>} props.rows wiersze
 * @param {Function} props.rowKey funkcja klucza wiersza
 * @param {string} props.defaultSort klucz domyślnego sortowania
 * @returns {JSX.Element} tabela
 */
function SortableTable({ columns, rows, rowKey, defaultSort }) {
    const [sort, setSort] = useState({ key: defaultSort, desc: true });
    const sorted = useMemo(() => {
        const column = columns.find((c) => c.key === sort.key) ?? columns[0];
        return [...rows].sort((a, b) => {
            const va = column.value(a) ?? -Infinity;
            const vb = column.value(b) ?? -Infinity;
            const result = typeof va === 'string' ? va.localeCompare(vb, 'pl') : va - vb;
            return sort.desc ? -result : result;
        });
    }, [rows, columns, sort]);

    return (
        <TableContainer component={Paper} variant="outlined" sx={{ maxHeight: 560 }}>
            <Table size="small" stickyHeader>
                <TableHead>
                    <TableRow>
                        {columns.map((column) => (
                            <TableCell key={column.key} align={column.align ?? 'right'} sx={{ fontWeight: 600, whiteSpace: 'nowrap' }}>
                                <TableSortLabel active={sort.key === column.key} direction={sort.key === column.key && !sort.desc ? 'asc' : 'desc'}
                                    onClick={() => setSort({ key: column.key, desc: sort.key === column.key ? !sort.desc : true })}>
                                    {column.label}
                                </TableSortLabel>
                            </TableCell>
                        ))}
                    </TableRow>
                </TableHead>
                <TableBody>
                    {sorted.map((row) => (
                        <TableRow key={rowKey(row)} hover>
                            {columns.map((column) => (
                                <TableCell key={column.key} align={column.align ?? 'right'} sx={{ whiteSpace: 'nowrap' }}>
                                    {column.render ? column.render(row) : column.value(row)}
                                </TableCell>
                            ))}
                        </TableRow>
                    ))}
                </TableBody>
            </Table>
        </TableContainer>
    );
}

/**
 * Zakładka podsumowania pracy firmy.
 *
 * @param {object} props właściwości
 * @param {object} props.report raport statystyk
 * @returns {JSX.Element} podsumowanie
 */
function CompanySummary({ report }) {
    const { totals: t, previous: p } = report.summary;
    const prices = report.prices;
    return (
        <>
            <Grid container spacing={2} sx={{ mb: 2 }}>
                <Grid size={{ xs: 6, md: 3 }}><StatTile label="Zakończone zlecenia" value={num(t.orders)}
                    hint={`utworzono ${num(report.summary.ordersCreated)}`} change={changePercent(t.orders, p.orders)} /></Grid>
                <Grid size={{ xs: 6, md: 3 }}><StatTile label="Przejechany dystans" value={`${num(t.distanceKm)} km`}
                    hint={`śr. ${num(t.orders ? t.distanceKm / t.orders : null)} km / zlecenie`} change={changePercent(t.distanceKm, p.distanceKm)} /></Grid>
                <Grid size={{ xs: 6, md: 3 }}><StatTile label="Koszt pracy kierowców" value={pln0(t.driverCostPln)}
                    hint={`${num(t.workHours, 1)} h pracy`} change={changePercent(t.driverCostPln, p.driverCostPln)} lowerIsBetter /></Grid>
                <Grid size={{ xs: 6, md: 3 }}><StatTile label="Koszty" value={pln0(t.totalCostPln)}
                    hint={`${pln0(t.costPerOrder)} / zlecenie`} change={changePercent(t.totalCostPln, p.totalCostPln)} lowerIsBetter /></Grid>
                <Grid size={{ xs: 6, md: 3 }}><StatTile label="Koszt energii" value={pln0(t.depotCostPln + t.publicCostPln)}
                    hint={`w tym stacje publiczne ${pln0(t.publicCostPln)}`}
                    change={changePercent(t.depotCostPln + t.publicCostPln, p.depotCostPln + p.publicCostPln)} lowerIsBetter /></Grid>
                <Grid size={{ xs: 6, md: 3 }}><StatTile label="Koszt na km" value={t.costPerKm != null ? formatPln(t.costPerKm) : '–'}
                    hint={`energia ${t.energyCostPerKm != null ? formatPln(t.energyCostPerKm) : '–'} / km`}
                    change={changePercent(t.costPerKm, p.costPerKm)} lowerIsBetter /></Grid>
                <Grid size={{ xs: 6, md: 3 }}><StatTile label="Zużyta energia" value={`${num(t.energyKWh)} kWh`}
                    hint={`${num(t.kWhPer100Km, 1)} kWh / 100 km`} change={changePercent(t.energyKWh, p.energyKWh)} lowerIsBetter /></Grid>
                <Grid size={{ xs: 6, md: 3 }}><StatTile label="Czas pracy kierowców" value={`${num(t.workHours, 1)} h`}
                    hint={`jazda ${num(t.drivingHours, 1)} h · ładowanie ${num(t.chargingHours, 1)} h`} change={changePercent(t.workHours, p.workHours)} /></Grid>
            </Grid>

            <Grid container spacing={2}>
                <Grid size={{ xs: 12, lg: 8 }}>
                    <Paper variant="outlined" sx={{ p: 2 }}>
                        <Typography variant="h6" gutterBottom>Koszty w czasie</Typography>
                        <CostTimelineChart points={report.timeline} />
                    </Paper>
                </Grid>
                <Grid size={{ xs: 12, lg: 4 }}>
                    <Paper variant="outlined" sx={{ p: 2, mb: 2 }}>
                        <Typography variant="h6" gutterBottom>Struktura kosztów</Typography>
                        <CostStructureBar totals={t} />
                    </Paper>
                    <Paper variant="outlined" sx={{ p: 2 }}>
                        <Typography variant="h6" gutterBottom>Zlecenia utworzone w okresie</Typography>
                        {Object.entries(report.summary.ordersByStatus).map(([status, count]) => (
                            <Box key={status} sx={{ display: 'flex', justifyContent: 'space-between' }}>
                                <Typography variant="body2">{STATUS_LABELS[status] ?? status}</Typography>
                                <Typography variant="body2" sx={{ fontWeight: 600 }}>{count}</Typography>
                            </Box>
                        ))}
                        <Divider sx={{ my: 1 }} />
                        <Typography variant="body2">Pojazdy w użyciu: <strong>{report.summary.vehiclesUsed} / {report.summary.vehiclesTotal}</strong></Typography>
                        <Typography variant="body2">Aktywni kierowcy: <strong>{report.summary.driversActive} / {report.summary.driversTotal}</strong></Typography>
                    </Paper>
                </Grid>

                <Grid size={{ xs: 12, md: 6 }}>
                    <Paper variant="outlined" sx={{ p: 2, height: '100%' }}>
                        <Typography variant="h6" gutterBottom>Ceny energii</Typography>
                        <PriceRow label="Prąd w bazie" value={prices.depotPrice} />
                        <PriceRow label="Średnio zapłacone na stacjach publicznych" value={prices.avgPublicPricePaid} />
                        <PriceRow label="Średnia cena całej energii" value={prices.avgPricePaid} />
                        <Divider sx={{ my: 1 }} />
                        <Typography variant="body2" color="text.secondary" gutterBottom>
                            Cennik stacji EIPA ({prices.stationsWithPrice} stacji z ceną)
                        </Typography>
                        <PriceRow label="Najtaniej" value={prices.stationMinPrice} />
                        <PriceRow label="Mediana" value={prices.stationMedianPrice} />
                        <PriceRow label="Najdrożej" value={prices.stationMaxPrice} />
                        <PriceRow label="Cena domyślna (stacja bez ceny)" value={prices.defaultPublicPrice} />
                        <Divider sx={{ my: 1 }} />
                        <Box sx={{ display: 'flex', justifyContent: 'space-between' }}>
                            <Typography variant="body2">Koszt godziny pracy kierowcy</Typography>
                            <Typography variant="body2" sx={{ fontWeight: 600 }}>{formatPln(prices.driverCostPerHour)}</Typography>
                        </Box>
                    </Paper>
                </Grid>
            </Grid>
        </>
    );
}

/**
 * Wiersz z ceną energii.
 *
 * @param {object} props właściwości
 * @param {string} props.label opis ceny
 * @param {number|null} props.value cena w zł/kWh
 * @returns {JSX.Element} wiersz
 */
function PriceRow({ label, value }) {
    return (
        <Box sx={{ display: 'flex', justifyContent: 'space-between' }}>
            <Typography variant="body2">{label}</Typography>
            <Typography variant="body2" sx={{ fontWeight: 600 }}>{value != null ? `${num(value, 2)} zł/kWh` : '–'}</Typography>
        </Box>
    );
}

/** Kolumny tabeli kierowców. */
const DRIVER_COLUMNS = [
    { key: 'name', label: 'Kierowca', align: 'left', value: (d) => d.name, render: (d) => <><strong>{d.name}</strong><Typography variant="caption" display="block" color="text.secondary">ID {d.employeeId}</Typography></> },
    { key: 'base', label: 'Baza', align: 'left', value: (d) => d.baseName ?? '' },
    { key: 'orders', label: 'Zlecenia', value: (d) => d.totals.orders },
    { key: 'km', label: 'Dystans [km]', value: (d) => d.totals.distanceKm, render: (d) => num(d.totals.distanceKm) },
    { key: 'work', label: 'Czas pracy [h]', value: (d) => d.totals.workHours, render: (d) => num(d.totals.workHours, 1) },
    { key: 'driving', label: 'Jazda [h]', value: (d) => d.totals.drivingHours, render: (d) => num(d.totals.drivingHours, 1) },
    { key: 'charging', label: 'Ładowanie [h]', value: (d) => d.totals.chargingHours, render: (d) => num(d.totals.chargingHours, 1) },
    { key: 'avg', label: 'Śr. zlecenie [h]', value: (d) => d.avgOrderHours, render: (d) => num(d.avgOrderHours, 1) },
    { key: 'driverCost', label: 'Koszt pracy', value: (d) => d.totals.driverCostPln, render: (d) => pln0(d.totals.driverCostPln) },
    { key: 'cost', label: 'Koszt tras', value: (d) => d.totals.totalCostPln, render: (d) => pln0(d.totals.totalCostPln) },
];

/**
 * Zakładka statystyk kierowców.
 *
 * @param {object} props właściwości
 * @param {object} props.report raport statystyk
 * @returns {JSX.Element} statystyki kierowców
 */
function DriversStatistics({ report }) {
    const active = report.drivers.filter((d) => d.totals.orders > 0);
    const totalHours = active.reduce((sum, d) => sum + d.totals.workHours, 0);
    const driverCost = active.reduce((sum, d) => sum + d.totals.driverCostPln, 0);
    const orders = active.reduce((sum, d) => sum + d.totals.orders, 0);
    return (
        <>
            <Grid container spacing={2} sx={{ mb: 2 }}>
                <Grid size={{ xs: 6, md: 3 }}><StatTile label="Aktywni kierowcy" value={`${active.length} / ${report.drivers.length}`} /></Grid>
                <Grid size={{ xs: 6, md: 3 }}><StatTile label="Łączny czas pracy" value={`${num(totalHours, 1)} h`}
                    hint={active.length ? `śr. ${num(totalHours / active.length, 1)} h na kierowcę` : undefined} /></Grid>
                <Grid size={{ xs: 6, md: 3 }}><StatTile label="Koszt pracy kierowców" value={pln0(driverCost)}
                    hint={`${formatPln(report.prices.driverCostPerHour)} / h`} /></Grid>
                <Grid size={{ xs: 6, md: 3 }}><StatTile label="Śr. czas zlecenia"
                    value={`${num(orders ? totalHours / orders : null, 1)} h`} hint={`${orders} zakończonych zleceń`} /></Grid>
            </Grid>
            <SortableTable columns={DRIVER_COLUMNS} rows={report.drivers} rowKey={(d) => d.employeeId} defaultSort="work" />
        </>
    );
}

/** Kolumny tabeli klas pojazdów. */
const TYPE_COLUMNS = [
    { key: 'type', label: 'Klasa', align: 'left', value: (t) => VEHICLE_TYPE_LABELS[t.vehicleType], render: (t) => <><strong>{VEHICLE_TYPE_LABELS[t.vehicleType]}</strong><Typography variant="caption" display="block" color="text.secondary">{t.displayName}</Typography></> },
    { key: 'count', label: 'Pojazdy', value: (t) => t.vehicleCount },
    { key: 'orders', label: 'Zlecenia', value: (t) => t.totals.orders },
    { key: 'km', label: 'Dystans [km]', value: (t) => t.totals.distanceKm, render: (t) => num(t.totals.distanceKm) },
    { key: 'kwh100', label: 'kWh / 100 km', value: (t) => t.totals.kWhPer100Km, render: (t) => num(t.totals.kWhPer100Km, 1) },
    { key: 'energyCost', label: 'Koszt energii', value: (t) => t.totals.depotCostPln + t.totals.publicCostPln, render: (t) => pln0(t.totals.depotCostPln + t.totals.publicCostPln) },
    { key: 'cost', label: 'Koszt razem', value: (t) => t.totals.totalCostPln, render: (t) => pln0(t.totals.totalCostPln) },
    { key: 'costKm', label: 'Koszt / km', value: (t) => t.totals.costPerKm, render: (t) => (t.totals.costPerKm != null ? formatPln(t.totals.costPerKm) : '–') },
];

/** Kolumny tabeli pojazdów. */
const VEHICLE_COLUMNS = [
    { key: 'reg', label: 'Pojazd', align: 'left', value: (v) => v.registrationNumber, render: (v) => <><strong>{v.registrationNumber}</strong><Typography variant="caption" display="block" color="text.secondary">{v.model}</Typography></> },
    { key: 'type', label: 'Klasa', align: 'left', value: (v) => VEHICLE_TYPE_LABELS[v.vehicleType] ?? '' },
    { key: 'base', label: 'Baza', align: 'left', value: (v) => v.baseName ?? '' },
    { key: 'orders', label: 'Zlecenia', value: (v) => v.totals.orders },
    { key: 'km', label: 'Dystans [km]', value: (v) => v.totals.distanceKm, render: (v) => num(v.totals.distanceKm) },
    { key: 'mileage', label: 'Przebieg [km]', value: (v) => v.totalMileageKm, render: (v) => num(v.totalMileageKm) },
    { key: 'energy', label: 'Energia [kWh]', value: (v) => v.totals.energyKWh, render: (v) => num(v.totals.energyKWh) },
    { key: 'kwh100', label: 'kWh / 100 km', value: (v) => v.totals.kWhPer100Km, render: (v) => num(v.totals.kWhPer100Km, 1) },
    { key: 'publicKWh', label: 'Ładowane publicznie [kWh]', value: (v) => v.totals.publicKWh, render: (v) => num(v.totals.publicKWh) },
    { key: 'energyCost', label: 'Koszt energii', value: (v) => v.totals.depotCostPln + v.totals.publicCostPln, render: (v) => pln0(v.totals.depotCostPln + v.totals.publicCostPln) },
    { key: 'cost', label: 'Koszt razem', value: (v) => v.totals.totalCostPln, render: (v) => pln0(v.totals.totalCostPln) },
    { key: 'costKm', label: 'Koszt / km', value: (v) => v.totals.costPerKm, render: (v) => (v.totals.costPerKm != null ? formatPln(v.totals.costPerKm) : '–') },
];

/**
 * Zakładka statystyk pojazdów i klas pojazdów.
 *
 * @param {object} props właściwości
 * @param {object} props.report raport statystyk
 * @returns {JSX.Element} statystyki pojazdów
 */
function VehiclesStatistics({ report }) {
    const [typeFilter, setTypeFilter] = useState('ALL');
    const vehicles = typeFilter === 'ALL' ? report.vehicles : report.vehicles.filter((v) => v.vehicleType === typeFilter);
    const t = report.summary.totals;
    return (
        <>
            <Grid container spacing={2} sx={{ mb: 2 }}>
                <Grid size={{ xs: 6, md: 3 }}><StatTile label="Pojazdy w użyciu" value={`${report.summary.vehiclesUsed} / ${report.summary.vehiclesTotal}`}
                    hint="pojazdy z co najmniej jednym zakończonym zleceniem" /></Grid>
                <Grid size={{ xs: 6, md: 3 }}><StatTile label="Przejechany dystans" value={`${num(t.distanceKm)} km`} /></Grid>
                <Grid size={{ xs: 6, md: 3 }}><StatTile label="Koszt energii" value={pln0(t.depotCostPln + t.publicCostPln)}
                    hint={`${num(t.energyKWh)} kWh · ${num(t.chargingStops)} postojów na ładowanie`} /></Grid>
                <Grid size={{ xs: 6, md: 3 }}><StatTile label="Średnie zużycie" value={`${num(t.kWhPer100Km, 1)} kWh/100 km`}
                    hint={t.energyCostPerKm != null ? `${formatPln(t.energyCostPerKm)} energii na km` : undefined} /></Grid>
            </Grid>

            <Typography variant="h6" gutterBottom>Klasy pojazdów</Typography>
            <Box sx={{ mb: 3 }}>
                <SortableTable columns={TYPE_COLUMNS} rows={report.vehicleTypes} rowKey={(row) => row.vehicleType} defaultSort="km" />
            </Box>

            <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', mb: 1, gap: 2, flexWrap: 'wrap' }}>
                <Typography variant="h6">Pojazdy</Typography>
                <TextField select size="small" label="Klasa" value={typeFilter} onChange={(e) => setTypeFilter(e.target.value)} sx={{ minWidth: 200 }}>
                    <MenuItem value="ALL">Wszystkie</MenuItem>
                    {Object.entries(VEHICLE_TYPE_LABELS).map(([value, label]) => <MenuItem key={value} value={value}>{label}</MenuItem>)}
                </TextField>
            </Box>
            <SortableTable columns={VEHICLE_COLUMNS} rows={vehicles} rowKey={(v) => v.vehicleId} defaultSort="km" />
        </>
    );
}

/**
 * Panel statystyk menedżera: podsumowanie firmy, kierowcy, pojazdy.
 *
 * @returns {JSX.Element} panel statystyk
 */
export default function StatisticsView() {
    const [preset, setPreset] = useState(30);
    const [range, setRange] = useState(() => presetRange(30));
    const [tab, setTab] = useState('firma');
    const [report, setReport] = useState(null);
    const [loading, setLoading] = useState(false);
    const [error, setError] = useState('');
    const [simulationOpen, setSimulationOpen] = useState(false);

    // Pobiera raport za wybrany okres
    const fetchReport = useCallback(async () => {
        setLoading(true);
        setError('');
        try {
            const query = new URLSearchParams(range).toString();
            const response = await fetch(`/api/statistics?${query}`, { headers: authHeaders() });
            if (!response.ok) {
                const details = await response.text();
                setError(`Nie udało się pobrać statystyk (HTTP ${response.status})${details ? `: ${details}` : ''}`);
                return;
            }
            setReport(await response.json());
        } catch (err) {
            setError(`Nie udało się pobrać statystyk: ${err.message}`);
        } finally {
            setLoading(false);
        }
    }, [range]);

    // Pobiera raport po zmianie okresu
    useEffect(() => {
        // eslint-disable-next-line react-hooks/set-state-in-effect
        fetchReport();
    }, [fetchReport]);

    return (
        <Box>
            <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: 2, mb: 2 }}>
                <Typography variant="h4">Statystyki firmy</Typography>
                <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, flexWrap: 'wrap' }}>
                    <ToggleButtonGroup size="small" exclusive value={preset} onChange={(_, value) => {
                        if (value == null) return;
                        setPreset(value);
                        if (value !== 'custom') setRange(presetRange(value));
                    }}>
                        {PRESETS.map((days) => <ToggleButton key={days} value={days}>{days} dni</ToggleButton>)}
                        <ToggleButton value="custom">Własny</ToggleButton>
                    </ToggleButtonGroup>
                    {preset === 'custom' && (
                        <>
                            <TextField type="date" size="small" label="Od" value={range.from} slotProps={{ inputLabel: { shrink: true } }}
                                onChange={(e) => e.target.value && setRange((r) => ({ ...r, from: e.target.value }))} />
                            <TextField type="date" size="small" label="Do" value={range.to} slotProps={{ inputLabel: { shrink: true } }}
                                onChange={(e) => e.target.value && setRange((r) => ({ ...r, to: e.target.value }))} />
                        </>
                    )}
                    <Button variant="outlined" startIcon={<RefreshIcon />} onClick={fetchReport} disabled={loading}>Odśwież</Button>
                    <Button variant="outlined" color="warning" startIcon={<ScienceIcon />} onClick={() => setSimulationOpen(true)}>
                        Symulacja floty
                    </Button>
                </Box>
            </Box>
            <FleetSimulationDialog open={simulationOpen} onClose={() => setSimulationOpen(false)} onFinished={fetchReport} />

            <Tabs value={tab} onChange={(_, value) => setTab(value)} sx={{ mb: 2, borderBottom: 1, borderColor: 'divider' }}>
                <Tab value="firma" label="Podsumowanie firmy" />
                <Tab value="kierowcy" label="Kierowcy" />
                <Tab value="pojazdy" label="Pojazdy i klasy" />
            </Tabs>

            {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}
            {loading && !report && <Box sx={{ display: 'flex', justifyContent: 'center', p: 4 }}><CircularProgress /></Box>}
            {report && (
                <Box sx={{ opacity: loading ? 0.5 : 1, transition: 'opacity 0.2s' }}>
                    <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
                        Okres {report.from} – {report.to}. Koszty liczone z rozliczeń zakończonych tras: praca kierowców,
                        energia z bazy i ładowanie na stacjach publicznych.
                    </Typography>
                    {tab === 'firma' && <CompanySummary report={report} />}
                    {tab === 'kierowcy' && <DriversStatistics report={report} />}
                    {tab === 'pojazdy' && <VehiclesStatistics report={report} />}
                </Box>
            )}
        </Box>
    );
}
