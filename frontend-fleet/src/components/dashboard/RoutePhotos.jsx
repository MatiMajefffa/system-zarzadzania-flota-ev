/** @module components/dashboard/RoutePhotos */

import { useEffect, useState } from 'react';
import { Box, Dialog, DialogContent, DialogTitle, Typography } from '@mui/material';

// Nazwy typów zdjęć
const PHOTO_TYPE_LABELS = { ODBIOR: 'Odbiór pojazdu', ZWROT: 'Zwrot pojazdu' };

/**
 * Zwraca nagłówki z tokenem.
 *
 * @returns nagłówki HTTP z tokenem JWT
 */
const authHeaders = () => ({ Authorization: `Bearer ${localStorage.getItem('token')}` });

/**
 * Zwraca datę i godzinę w krótkim formacie.
 *
 * @param value data i godzina
 * @returns tekst daty
 */
const formatDate = (value) => new Date(value).toLocaleString('pl-PL', { dateStyle: 'short', timeStyle: 'short' });

/**
 * Pobiera zdjęcia trasy jako adresy do wyświetlenia.
 *
 * @param routeId ID trasy
 * @returns zdjęcia z adresami do wyświetlenia
 */
async function loadPhotos(routeId) {
    const response = await fetch(`/api/routes/${routeId}/photos`, { headers: authHeaders() });
    if (!response.ok) return [];
    const list = await response.json();
    return Promise.all(list.map(async (photo) => {
        const file = await fetch(`/api/routes/photos/${photo.id}`, { headers: authHeaders() });
        return { ...photo, url: file.ok ? URL.createObjectURL(await file.blob()) : null };
    }));
}

/**
 * Miniatury zdjęć kierowcy z odbioru i zwrotu pojazdu.
 *
 * @param props właściwości komponentu
 * @param props.routeId ID trasy
 */
export default function RoutePhotos({ routeId }) {
    const [photos, setPhotos] = useState([]);
    const [loaded, setLoaded] = useState(false);
    const [preview, setPreview] = useState(null);

    // Pobiera zdjęcia i zwalnia je po zamknięciu
    useEffect(() => {
        if (!routeId) return undefined;
        let active = true;
        let urls = [];
        loadPhotos(routeId)
            .then((data) => {
                urls = data.map((photo) => photo.url).filter(Boolean);
                if (active) setPhotos(data);
                else urls.forEach((url) => URL.revokeObjectURL(url));
            })
            .catch((err) => console.error(err))
            .finally(() => { if (active) setLoaded(true); });
        return () => {
            active = false;
            urls.forEach((url) => URL.revokeObjectURL(url));
        };
    }, [routeId]);

    if (!loaded) return <Typography variant="body2" color="text.secondary">Wczytywanie zdjęć...</Typography>;
    if (photos.length === 0) return <Typography variant="body2" color="text.secondary">Kierowca nie dodał jeszcze zdjęć.</Typography>;

    return (
        <>
            <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', mt: 1 }}>
                {photos.map((photo) => (
                    <Box key={photo.id} sx={{ textAlign: 'center' }}>
                        {photo.url ? (
                            <Box component="img" src={photo.url} alt={PHOTO_TYPE_LABELS[photo.type]} onClick={() => setPreview(photo)}
                                 sx={{ width: 160, height: 120, objectFit: 'cover', borderRadius: 1, cursor: 'pointer', border: '1px solid', borderColor: 'divider' }} />
                        ) : (
                            <Typography variant="body2" color="error">Nie udało się wczytać zdjęcia.</Typography>
                        )}
                        <Typography variant="caption" display="block">{PHOTO_TYPE_LABELS[photo.type] ?? photo.type}</Typography>
                        <Typography variant="caption" display="block" color="text.secondary">{formatDate(photo.createdAt)}</Typography>
                    </Box>
                ))}
            </Box>

            {/* Podgląd zdjęcia w pełnym rozmiarze */}
            <Dialog open={Boolean(preview)} onClose={() => setPreview(null)} maxWidth="lg">
                <DialogTitle>{preview && `${PHOTO_TYPE_LABELS[preview.type] ?? preview.type}, ${formatDate(preview.createdAt)}`}</DialogTitle>
                <DialogContent>
                    {preview && <Box component="img" src={preview.url} alt={PHOTO_TYPE_LABELS[preview.type]} sx={{ maxWidth: '100%', maxHeight: '80vh' }} />}
                </DialogContent>
            </Dialog>
        </>
    );
}
