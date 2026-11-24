/** @module components/dashboard/RoutePlanDetails */

import { Alert, Table, TableBody, TableCell, TableHead, TableRow, Typography } from '@mui/material';
import { formatChargingStop, formatMinutes, formatPln } from './routeFormat';

/**
 * Szczegóły zaplanowanej trasy: czas, koszt, postoje i porównanie pojazdów.
 *
 * @param props właściwości komponentu
 * @param props.route zaplanowana trasa
 */
export default function RoutePlanDetails({ route }) {
    const stops = route.chargingStops ?? [];
    const cost = route.cost;
    const alternatives = route.alternatives ?? [];

    return (
        <>
            {route.selectionReason && <Alert severity="info" sx={{ my: 1 }}>{route.selectionReason}</Alert>}
            <Typography variant="body2"><b>Pojazd:</b> {route.vehicleRegistrationNumber}{route.vehicleModel && ` (${route.vehicleModel})`}</Typography>
            <Typography variant="body2"><b>Dystans:</b> {route.distanceKm?.toFixed(1)} km</Typography>
            <Typography variant="body2">
                <b>Czas dojazdu do celu:</b> {formatMinutes(route.totalDurationMinutes)}
                {route.chargingMinutes > 0 && ` (${formatMinutes(route.drivingMinutes)} jazdy + ${formatMinutes(route.chargingMinutes)} ładowania)`}
            </Typography>
            <Typography variant="body2"><b>Temperatura:</b> {route.temperatureC?.toFixed(1)}°C</Typography>
            <Typography variant="body2"><b>Zużycie:</b> {route.consumptionKWhPerKm?.toFixed(2)} kWh/km</Typography>
            <Typography variant="body2"><b>Energia:</b> {route.energyRequiredKWh?.toFixed(1)} kWh</Typography>
            {/* Koszt trasy */}
            {cost && (
                <Typography variant="body2">
                    <b>Koszt trasy (tam i z powrotem):</b> {formatPln(cost.totalPln)}
                    {' '}(prąd w bazie {formatPln(cost.depotEnergyCostPln)}
                    {cost.publicChargingCostPln > 0 && `, ładowanie po drodze ${formatPln(cost.publicChargingCostPln)}`}
                    , czas kierowcy {formatPln(cost.timeCostPln)}
                    {cost.lowSocPenaltyPln > 0 && `, kara za niską baterię ${formatPln(cost.lowSocPenaltyPln)}`}).
                    {' '}Powrót do bazy z {Math.round(cost.finalSocPercent)}% baterii.
                </Typography>
            )}
            <Typography variant="body2"><b>Postoje ładowania:</b> {stops.length || 'brak, wystarczy baterii na powrót'}</Typography>
            {/* Postoje ładowania */}
            {stops.map((stop, index) => (
                <Typography key={`${stop.name}-${index}`} variant="body2">
                    {index + 1}. {stop.name}: {formatChargingStop(stop)}
                </Typography>
            ))}

            {/* Tabela porównanych pojazdów */}
            {alternatives.length > 1 && (
                <>
                    <Typography variant="body2" sx={{ mt: 1 }}><b>Porównane pojazdy:</b></Typography>
                    <Table size="small">
                        <TableHead>
                            <TableRow>
                                <TableCell>Pojazd</TableCell>
                                <TableCell align="right">Koszt</TableCell>
                                <TableCell align="right">Czas</TableCell>
                                <TableCell align="right">Postoje</TableCell>
                                <TableCell align="right">Bateria po powrocie</TableCell>
                            </TableRow>
                        </TableHead>
                        <TableBody>
                            {alternatives.map((option) => (
                                <TableRow key={option.vehicleId} selected={option.vehicleId === route.assignedVehicleId}>
                                    <TableCell>{option.registrationNumber} ({option.model})</TableCell>
                                    {option.feasible ? (
                                        <>
                                            <TableCell align="right">{formatPln(option.totalCostPln)}</TableCell>
                                            <TableCell align="right">{formatMinutes(option.totalDurationMinutes)}</TableCell>
                                            <TableCell align="right">{option.chargingStops}</TableCell>
                                            <TableCell align="right">{Math.round(option.finalSocPercent)}%</TableCell>
                                        </>
                                    ) : (
                                        <TableCell colSpan={4} align="right">{option.note}</TableCell>
                                    )}
                                </TableRow>
                            ))}
                        </TableBody>
                    </Table>
                </>
            )}
        </>
    );
}
