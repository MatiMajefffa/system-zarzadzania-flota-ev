/** @module components/dashboard/MapView */

import { Box, Paper, TextField, Button, Alert } from '@mui/material';
import SyncIcon from '@mui/icons-material/Sync';
import SearchIcon from '@mui/icons-material/Search';
import { MapContainer, TileLayer, Marker, Popup } from 'react-leaflet';

// Nazwy statusów stacji
const STATUS_LABELS = {
    WOLNA: 'Wolna',
    ZAJETA: 'Zajęta',
    NIEDOSTEPNA: 'Niedostępna',
    BRAK_DANYCH: 'Brak danych'
};

/**
 * Mapa stacji ładowania i baz z wyszukiwarką.
 *
 * @param props właściwości komponentu
 * @param props.userRole rola użytkownika
 * @param props.handleSync pobiera stacje z zewnętrznego źródła
 * @param props.loading czy trwa wczytywanie
 * @param props.searchAddress szukany adres
 * @param props.setSearchAddress zmienia szukany adres
 * @param props.handleSearchByAddress wyszukuje stacje przy adresie
 * @param props.radiusKm promień wyszukiwania w km
 * @param props.setRadiusKm zmienia promień
 * @param props.message komunikat dla użytkownika
 * @param props.centerCoords środek mapy
 * @param props.stations stacje ładowania
 * @param props.bases bazy floty
 * @param props.baseIcon ikona bazy
 * @param props.MapController komponent przesuwający mapę
 */
export default function MapView({
                                    userRole, handleSync, loading, searchAddress, setSearchAddress,
                                    handleSearchByAddress, radiusKm, setRadiusKm, message, centerCoords,
                                    stations, bases, baseIcon, MapController
                                }) {
    return (
        <Box sx={{ display: 'flex', flexDirection: 'column', gap: 2, height: '100%' }}>
            <Paper sx={{ p: 2, display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap' }}>
                {userRole === 'MANAGER' && (
                    <Button variant="contained" color="success" startIcon={<SyncIcon />} onClick={handleSync} disabled={loading}>
                        Pobierz Stacje (EIPA)
                    </Button>
                )}
                <Box sx={{ flexGrow: 1 }} />
                <TextField size="small" label="Miasto / Adres" value={searchAddress} onChange={(e) => setSearchAddress(e.target.value)} onKeyDown={(e) => e.key === 'Enter' && handleSearchByAddress()} />
                <TextField size="small" label="Promień (km)" type="number" value={radiusKm} onChange={(e) => setRadiusKm(e.target.value)} sx={{ width: 100 }} />
                <Button variant="contained" color="primary" startIcon={<SearchIcon />} onClick={handleSearchByAddress} disabled={loading}>
                    Szukaj
                </Button>
            </Paper>

            {message.text && <Alert severity={message.type}>{message.text}</Alert>}

            <Paper sx={{ height: 'calc(100vh - 200px)', minHeight: '500px', borderRadius: 2, overflow: 'hidden' }}>
                <MapContainer center={[centerCoords.lat, centerCoords.lng]} zoom={10} style={{ height: '100%', width: '100%' }}>
                    <TileLayer url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png" />
                    <MapController center={centerCoords} />

                    {/* Znaczniki stacji ładowania */}
                    {stations.map((st) => (
                        st.latitude && st.longitude && (
                            <Marker key={`station-${st.id}`} position={[st.latitude, st.longitude]}>
                                <Popup>
                                    <strong>{st.name}</strong><br />
                                    Moc: {st.powerKW || 22} kW<br />
                                    {st.pricePerKWh != null && <>Cena: {st.pricePerKWh.toFixed(2)} zł/kWh<br /></>}
                                    Status: {STATUS_LABELS[st.status] || 'Brak danych'}
                                    {st.totalPoints > 0 && st.freePoints != null && ` (wolne punkty: ${st.freePoints}/${st.totalPoints})`}<br />
                                    {st.statusUpdatedAt && <>Aktualizacja: {new Date(st.statusUpdatedAt).toLocaleTimeString('pl-PL')}<br /></>}
                                    Źródło: {st.source}
                                </Popup>
                            </Marker>
                        )
                    ))}

                    {/* Znaczniki baz */}
                    {bases.map((baza) => (
                        <Marker key={`base-${baza.id}`} position={[baza.latitude, baza.longitude]} icon={baseIcon}>
                            <Popup>
                                <strong style={{ color: '#1976d2' }}>{baza.name}</strong><br />
                                Główny parking floty EV
                            </Popup>
                        </Marker>
                    ))}
                </MapContainer>
            </Paper>
        </Box>
    );
}
