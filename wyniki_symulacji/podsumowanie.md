# Wyniki symulacji pracy floty — 180 dni

Symulacja objęła okres **11.06.2026 – 07.12.2026** (180 dni kalendarzowych: 128 dni roboczych, 26 sobót, 26 niedziel bez pracy).
Wszystkie liczby pochodzą z bazy danych systemu po zakończeniu symulacji. Trasy, ładowanie, czasy i koszty zostały policzone
tym samym kodem, którego używa aplikacja (planowanie trasy przez OSRM, wybór najtańszego auta, postoje na ładowanie,
rozliczenie trasy). Parametry symulacji opisuje plik [parametry_symulacji.md](parametry_symulacji.md).

Pliki w katalogu:

| Plik | Zawartość |
|---|---|
| `podsumowanie.json` | zestawienie okresów 7/30/90/180 dni z porównaniem z poprzednim okresem, klasy aut, zdarzenia |
| `trasy.csv` | każda zrealizowana trasa (23 666 wierszy): czasy, dystans, energia, koszty |
| `kierowcy.csv` | 60 kierowców: liczba tras, dni pracy, czas pracy i jazdy, koszty |
| `pojazdy.csv` | 90 aut: dane techniczne, trasy, dystans, energia, koszty |
| `klasy_pojazdow.csv` | zestawienie dla klas: osobowe, małe dostawcze, duże dostawcze |
| `bazy.csv` | zestawienie dla 10 baz |
| `koszty_dzienne.csv` | wyniki dzień po dniu |
| `eksport_wynikow.py` | skrypt, który utworzył powyższe pliki z bazy danych |

Pliki CSV używają średnika jako separatora i przecinka dziesiętnego (otwierają się bezpośrednio w polskim Excelu).

## Wyniki za cały okres (180 dni)

| Wskaźnik | Wartość |
|---|---|
| Zrealizowane trasy | 23 666 |
| Przejechany dystans | 3 037 813 km |
| Zużyta energia | 727 478 kWh (23,95 kWh/100 km) |
| — ładowanie w bazach | 702 926 kWh (96,6%) |
| — ładowanie na stacjach publicznych | 24 551 kWh (3,4%), 2 398 tras (10,1%) |
| Koszt energii | 689 452 zł (baza 632 646 zł, stacje publiczne 56 806 zł) |
| Koszt pracy kierowców | 3 485 179 zł |
| **Koszt całkowity** | **4 174 630 zł** |
| Udział kosztu kierowców / energii | 83,5% / 16,5% |
| Koszt 1 km | 1,37 zł |
| Średnia trasa | 128,4 km, 176,40 zł |
| Czas pracy kierowców na trasach | 58 086 h (jazda 51 439 h, ładowanie 731 h, reszta to postoje u klientów) |

## Klasy pojazdów

| Klasa | Trasy | Dystans [km] | kWh/100 km | Trasy z ładowaniem publicznym | Koszt całkowity [zł] | Koszt 1 km [zł] |
|---|---|---|---|---|---|---|
| Osobowe | 7 794 | 996 685 | 19,94 | 2 | 1 306 982 | 1,31 |
| Małe dostawcze | 7 964 | 1 022 879 | 21,29 | 1 512 | 1 401 121 | 1,37 |
| Duże dostawcze | 7 908 | 1 018 249 | 30,54 | 884 | 1 466 527 | 1,44 |

Auta osobowe (baterie 90–112 kWh) prawie nigdy nie musiały ładować się po drodze. Małe dostawcze mają baterie 33–50 kWh,
więc najczęściej korzystały ze stacji publicznych, mimo że zużywają mniej energii na kilometr niż duże dostawcze.

## Porównanie z poprzednim okresem

Wszystkie okresy kończą się na ostatnim dniu symulacji (07.12.2026). Porównanie liczone jest tylko wtedy,
gdy poprzedni okres tej samej długości w całości mieści się w symulacji.

| Okres | Daty | Trasy | Koszt całkowity [zł] | Zmiana kosztu wobec poprzedniego okresu |
|---|---|---|---|---|
| 7 dni | 01.12 – 07.12 | 921 | 165 041 | +2,15% (wobec 24.11 – 30.11) |
| 30 dni | 08.11 – 07.12 | 3 841 | 684 514 | −3,24% (wobec 09.10 – 07.11) |
| 90 dni | 09.09 – 07.12 | 11 882 | 2 092 039 | +0,45% (wobec 11.06 – 08.09) |
| 180 dni | 11.06 – 07.12 | 23 666 | 4 174 630 | brak porównania |

Różnice są małe, bo parametry symulacji są takie same przez cały okres. Spadek o 3,24% w okresie 30-dniowym
wynika z kalendarza: okres 08.11 – 07.12 zawiera 5 niedziel, a poprzedni (09.10 – 07.11) tylko 4, czyli o jeden dzień
pracy mniej.

### Dlaczego panel Statystyki pokazuje dla 180 dni bardzo duże procenty

Panel porównuje wybrany okres z poprzednim okresem tej samej długości, a przyciski 7/30/90/180 dni liczą okres
**kończący się dzisiaj**. Symulacja kończy się **wczoraj**, więc oba przedziały są przesunięte o jeden dzień:

- 180 dni w panelu to 12.06 – 08.12, a pierwszy dzień symulacji (11.06) wpada do okresu poprzedniego
  (14.12.2025 – 11.06.2026). Poprzedni okres ma więc dane tylko z jednego dnia, a porównanie 180 dni z 1 dniem daje
  wzrosty rzędu kilku tysięcy procent. Ta liczba nie opisuje zmiany w pracy floty, tylko brak danych sprzed symulacji.
- 7 dni w panelu zawiera dzisiejszy dzień, w którym nie ma jeszcze tras, czyli 6 dni z danymi wobec 7 dni w poprzednim
  okresie. Wychodzi sztuczny spadek o około 15%.

Dlatego w tym zestawieniu okresy kończą się na ostatnim dniu symulacji, a dla 180 dni porównania nie ma.

## Wniosek: przy przyjętych założeniach firma ma za mało kierowców

Symulacja została uruchomiona dla stałych założeń: 22–30 zleceń na bazę w dzień roboczy i 8–14 w sobotę,
6 kierowców i 9 aut w każdej bazie. Wynik pokazuje, że **przy takim napływie zleceń ograniczeniem firmy jest liczba
kierowców, a nie liczba aut ani infrastruktura ładowania.** Przemawiają za tym następujące dane z symulacji.

**1. Zleceń przybywa szybciej, niż kierowcy są w stanie je obsłużyć.**
Średnio z przedziałów do firmy wpływa ok. 260 zleceń w dzień roboczy i ok. 110 w sobotę, czyli ok. 235 na dzień pracy.
Kierowcy realizowali średnio **154 trasy dziennie** (ok. 15 na bazę, 2,56 trasy na kierowcę), czyli ok. 65% napływu.
Różnica co dzień powiększa kolejkę zleceń.

**2. Czas oczekiwania zleceń rośnie przez cały okres i nie stabilizuje się.**

| Miesiąc wyjazdu | Średni czas od przyjęcia zlecenia do wyjazdu |
|---|---|
| czerwiec | 77 h |
| lipiec | 285 h |
| sierpień | 540 h |
| wrzesień | 791 h |
| październik | 1 041 h |
| listopad | 1 279 h |
| grudzień | 1 421 h (ok. 59 dni) |

Wzrost jest niemal liniowy (ok. 250 h na miesiąc), co jest typowe dla kolejki, do której stale trafia więcej zleceń,
niż z niej wychodzi.

**3. Kierowcy są w pełni wykorzystani.**
Każdego dnia pracy pracowało wszystkich 60 kierowców (9 240 dniówek = 60 × 154 dni). Od pierwszego wyjazdu do ostatniego
powrotu mijało średnio 7,59 h przy zmianie 8–10 h, więc kierowcy nie mają już zapasu czasu na kolejne trasy.
W soboty realizowano prawie tyle tras co w dni robocze (3 800–4 000 tras w każdy dzień tygodnia od poniedziałku
do soboty), mimo że w soboty przyjmowano o ponad połowę mniej zleceń: kierowcy odrabiali zaległości z tygodnia.

**4. Auta nie są wąskim gardłem.**
W bazie jest 9 aut i 6 kierowców, więc w tym samym czasie w trasie mogło być najwyżej 6 aut z 9. Przeciętne auto było
w trasie ok. 4,2 h na dzień pracy (58 086 h tras / 90 aut / 154 dni), a przeciętny kierowca 6,3 h. Ładowanie zajęło
tylko 731 h z 58 086 h pracy (1,3%), a 96,6% energii auta pobrały w bazach. Dołożenie aut ani ładowarek nie skróciłoby
więc kolejki.

**5. Szacunek potrzebnej liczby kierowców.**
Przy wydajności zmierzonej w symulacji (2,56 trasy na kierowcę dziennie) obsłużenie ok. 235 zleceń dziennie wymaga
ok. 92 kierowców, czyli 9–10 na bazę zamiast 6. Odpowiada to mniej więcej jednemu kierowcy na każde auto. Jest to
szacunek liczony z wyników symulacji, a nie wynik osobnego przebiegu.

Koszty, dystanse, zużycie energii i czasy pracy na trasach nie zależą od kolejki i opisują pracę floty w tym okresie.
Zlecenia, których nie zrealizowano do końca okresu, nie są zapisywane w bazie jako trasy, więc nie ma ich w plikach CSV.

## Czas pracy kierowców

- 60 kierowców × 154 dni pracy = 9 240 dniówek.
- Średnio 6,29 h tras dziennie; od pierwszego wyjazdu do ostatniego powrotu średnio 7,59 h.
- 178 dniówek (1,9%) trwało dłużej niż 10 h (najdłuższa 11,02 h). Kierowca dostaje trasę tylko wtedy, gdy według planu
  zdąży wrócić przed końcem zmiany, ale rzeczywisty przebieg (np. kolejka do ładowarki) bywa dłuższy niż plan.

## Zdarzenia w systemie

| Zdarzenie | Liczba |
|---|---|
| Zdjęcia odbioru i zwrotu auta (trasy z ostatnich 30 dni) | 7 682 |
| Postoje na stacjach publicznych | 2 399 |
| Zgłoszenia kolejki do ładowarki w bazie | 18 408 |
| Zadania podłączenia auta do ładowarki (wykonane) | 3 682 |
| Zgłoszenia statusu trasy (ostatnie 3 dni) | 897 |
| Usterki | 97 |
| Zgłoszenia SOS | 8 |
| Wiadomości menedżera (zwykłe / ważne) | 179 / 50 |
| Powiadomienia o przydzieleniu trasy (ostatnie 3 dni) | 299 |
