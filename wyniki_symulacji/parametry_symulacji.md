# Parametry symulacji

Symulację uruchamia menedżer w panelu Statystyki (przycisk „Symulacja floty”). Wynik zastępuje dotychczasowe trasy,
zgłoszenia, powiadomienia i zadania ładowania, a stan aut (przebieg, bateria, baza) jest aktualizowany.
Parametry są w pliku `src/main/resources/application.properties` (sekcja `application.simulation.fleet`).

## Flota

- 10 baz: Katowice, Gliwice, Zabrze, Bytom, Sosnowiec, Tychy, Rybnik, Dąbrowa Górnicza, Chorzów, Ruda Śląska.
- 90 aut: w każdej bazie 3 auta każdej klasy (osobowe, małe dostawcze, duże dostawcze), 30 modeli z rzeczywistymi
  pojemnościami baterii, zużyciem energii i mocą ładowania (lista w `pojazdy.csv`).
- 60 kierowców: 6 na bazę.
- Ładowanie w bazie: 2 ładowarki po 22 kW na bazę, próg ładowania 80%.

## Zlecenia

- Adresy docelowe: pula 200 losowych adresów w województwie śląskim. Punkty losowane w prostokącie obejmującym
  województwo, zamieniane na adres przez wyszukiwarkę Nominatim (OpenStreetMap). Adres jest przyjmowany, jeśli leży
  w województwie śląskim, ma ulicę i miejscowość, a OSRM wyznacza do niego trasę z najbliższej bazy.
- Liczba zleceń na bazę: 22–30 w dni robocze, 8–14 w soboty, w niedziele brak (losowo z przedziału).
- Zlecenia przyjmowane między 7:00 a 16:00; klasa auta losowa.
- Kolejność obsługi: według kolejności przyjęcia (najstarsze pierwsze).

## Kierowcy

- Zmiana zaczyna się między 7:00 a 8:00 i trwa 8–10 h (losowo).
- Kierowca dostaje trasę tylko wtedy, gdy według planu zdąży wrócić do bazy przed końcem zmiany.
- Postój u klienta (rozładunek): 15 min.

## Trasy i koszty

- Trasa i auto wybierane przez ten sam algorytm co w aplikacji: najtańsze dostępne auto danej klasy w bazie,
  trasa przez OSRM, maks. 2 postoje na ładowanie w korytarzu 5 km od trasy, rezerwa 10% baterii, wolniejsze
  ładowanie powyżej 80%.
- Temperatura dnia z archiwum Open-Meteo (wpływa na zużycie energii).
- Ceny i koszty:
  - energia w bazie: 0,90 zł/kWh,
  - energia na stacjach publicznych: ceny z EIPA, a gdy stacja nie ma ceny, 2,40 zł/kWh,
  - praca kierowcy: 60 zł/h.
- Rozliczenie trasy: dystans, energia (baza i stacje publiczne), czas pracy, jazdy i ładowania oraz koszty liczone
  z przebiegu trasy po jej zakończeniu.

## Zdarzenia losowe

- Usterka: 0,4% tras, SOS: 0,04% tras.
- Wiadomość menedżera: z prawdopodobieństwem 15% dziennie na bazę.
- Zadanie podłączenia auta do ładowarki: 25% aut czekających w kolejce do ładowarki.
- Zdjęcia odbioru i zwrotu: tylko dla tras z ostatnich 30 dni. Zgłoszenia statusów i powiadomienia o trasach: tylko
  z ostatnich 3 dni, żeby nie zasypać list w aplikacji.
