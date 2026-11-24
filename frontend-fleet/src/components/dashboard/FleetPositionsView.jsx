/** @module components/dashboard/FleetPositionsView */

import { Box } from '@mui/material';
import { MapContainer, TileLayer, Marker, Popup } from 'react-leaflet';
import { getPhaseLabel, useDriverPositions } from './driverPositions';
import { formatEta, formatSoc } from './routeFormat';
import SimulationSpeedControl from './SimulationSpeedControl';

/**
 * Ujednolica nazwę bazy (bez przedrostka "Baza").
 *
 * @param name nazwa bazy
 * @returns nazwa bez przedrostka, małymi literami
 */
const normalizeBaseName = (name) => name.trim().toLowerCase().replace(/^baza\s+/, '');

/**
 * Zwraca imię i nazwisko kierowcy.
 *
 * @param driver kierowca
 * @returns imię i nazwisko albo e-mail
 */
const getDriverName = (driver) => (driver.firstName ? `${driver.firstName} ${driver.lastName}` : driver.email);

/**
 * Mapa pozycji pojazdów w trasie i w bazach.
 *
 * @param props właściwości komponentu
 * @param props.vehicles pojazdy
 * @param props.bases bazy floty
 * @param props.activeRoutes aktywne zlecenia
 * @param props.drivers kierowcy
 * @param props.carIcon ikona pojazdu
 * @param props.baseIcon ikona bazy
 */
export default function FleetPositionsView({ vehicles, bases, activeRoutes, drivers, carIcon, baseIcon }) {
    const positions = useDriverPositions();

    // Dopasowuje pozycje do aktywnych tras
    const routes = positions.map((position) => activeRoutes.find((route) => route.id === position.routeId));
    const movingVehicleIds = new Set(routes.filter(Boolean).map((route) => route.vehicleId));

    // Grupuje stojące pojazdy według baz
    const parkedByBase = bases.map((base) => ({
        base,
        vehicles: vehicles.filter((vehicle) => !movingVehicleIds.has(vehicle.id)
            && vehicle.currentBase && normalizeBaseName(vehicle.currentBase) === normalizeBaseName(base.name))
    })).filter((group) => group.vehicles.length > 0);

    return (
        <Box sx={{ height: 'calc(100vh - 112px)', minHeight: 500, borderRadius: 2, overflow: 'hidden', position: 'relative' }}>
            {/* Przyspieszenie symulacji nad mapą */}
            <Box sx={{ position: 'absolute', top: 12, right: 12, zIndex: 1000 }}>
                <SimulationSpeedControl />
            </Box>
            <MapContainer center={[50.27, 19.02]} zoom={9} style={{ height: '100%', width: '100%' }}>
                <TileLayer url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png" />

                {/* Znaczniki baz z pojazdami */}
                {parkedByBase.map(({ base, vehicles: parked }) => (
                    <Marker key={`base-${base.id}`} position={[base.latitude, base.longitude]} icon={baseIcon}>
                        <Popup>
                            <strong>{base.name}</strong><br />
                            {parked.map((vehicle) => (
                                <div key={vehicle.id}>{vehicle.registrationNumber}: {vehicle.stateOfCharge}%, {vehicle.isBlocked ? 'ZABLOKOWANY' : vehicle.status}</div>
                            ))}
                        </Popup>
                    </Marker>
                ))}

                {/* Znaczniki pojazdów w trasie */}
                {positions.map((position, index) => {
                    const route = routes[index];
                    const driver = route && drivers.find((candidate) => String(candidate.id) === String(route.employeeId));
                    return (
                        <Marker key={`route-${position.routeId}`} position={[position.latitude, position.longitude]} icon={carIcon}>
                            <Popup>
                                <strong>{route?.vehicleRegistrationNumber ?? `Trasa ${position.routeId}`}</strong><br />
                                {driver && <>Kierowca: {getDriverName(driver)}<br /></>}
                                {getPhaseLabel(position)}<br />
                                Postęp: {position.progressPercent}%
                                {formatSoc(position) && <><br />{formatSoc(position)}</>}
                                {formatEta(position) && <><br />{formatEta(position)}</>}
                            </Popup>
                        </Marker>
                    );
                })}
            </MapContainer>
        </Box>
    );
}
