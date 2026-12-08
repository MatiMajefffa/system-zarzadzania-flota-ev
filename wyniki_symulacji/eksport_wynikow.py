"""Eksport wyników symulacji floty z bazy do plików CSV/JSON (tylko odczyt). Użycie: python eksport_wynikow.py <katalog>"""
import csv
import io
import json
import subprocess
import sys
from collections import defaultdict, Counter
from datetime import date, datetime, timedelta

OUT = sys.argv[1]
PSQL = ["docker", "exec", "-i", "ev_postgres_container", "psql", "-U", "postgres", "-d", "ev_fleet_db", "-q"]

TYPE_NAMES = {"OSOBOWY": "Osobowy", "MALY_DOSTAWCZAK": "Mały dostawczy", "DUZY_DOSTAWCZAK": "Duży dostawczy"}


def query(sql):
    """Zwraca wiersze zapytania jako słowniki."""
    cmd = f"COPY ({sql}) TO STDOUT WITH CSV HEADER"
    res = subprocess.run(PSQL + ["-c", cmd], capture_output=True, check=True)
    return list(csv.DictReader(io.StringIO(res.stdout.decode("utf-8"))))


def f(v):
    return float(v) if v not in (None, "") else 0.0


def ts(v):
    return datetime.fromisoformat(v) if v else None


def write_csv(name, header, rows):
    with open(f"{OUT}/{name}", "w", newline="", encoding="utf-8-sig") as fh:
        w = csv.writer(fh, delimiter=";")
        w.writerow(header)
        for r in rows:
            w.writerow([str(x).replace(".", ",") if isinstance(x, float) else x for x in r])


def r2(x):
    return round(x, 2)


routes = query("""
select r.id, r.employee_id, r.vehicle_id, r.vehicle_registration_number reg, r.return_base_name base,
       r.end_address, r.created_at, r.started_at, r.arrived_at, r.finished_at,
       coalesce(r.finished_at, r.arrived_at, r.started_at, r.created_at) settled_at,
       v.vehicle_type, v.model,
       r.settled_distance_km km, r.settled_energy_kwh kwh, r.settled_depot_kwh depot_kwh, r.settled_public_kwh public_kwh,
       r.settled_depot_cost_pln depot_cost, r.settled_public_cost_pln public_cost, r.settled_driver_cost_pln driver_cost,
       r.settled_total_cost_pln total_cost, r.settled_work_minutes work_min, r.settled_driving_minutes driving_min,
       r.settled_charging_minutes charging_min,
       (select count(*) from route_charging_stops s where s.route_id = r.id) stops
from assigned_routes r left join vehicles v on v.id = r.vehicle_id
where r.status = 'ZAKONCZONA' order by r.id""")
drivers = {d["id"]: d for d in query("select id, first_name, last_name from users where role = 'DRIVER'")}
vehicles = query("select id, registration_number, model, vehicle_type, current_base, battery_capacitykwh, "
                 "consumptionkwh_per_km, max_charging_powerkw, total_mileage from vehicles order by id")
counts = {
    "zdjecia_tras": query("select count(*) n from route_photos")[0]["n"],
    "postoje_ladowania_publicznego": query("select count(*) n from route_charging_stops")[0]["n"],
    "adresy_w_puli": query("select count(*) n from simulation_addresses")[0]["n"],
}
reports = query("select type, count(*) n from reports group by type order by type")
notifications = query("select type, count(*) n from driver_notifications group by type order by type")
tasks = query("select status, count(*) n from charging_tasks group by status")

def base_name(name):
    return name[5:] if name and name.startswith("Baza ") else name


vehicles = [v for v in vehicles if v["vehicle_type"]]
for v in vehicles:
    v["current_base"] = base_name(v["current_base"])
for r in routes:
    r["base"] = base_name(r["base"])
    r["day"] = ts(r["settled_at"]).date()
    for k in ("km", "kwh", "depot_kwh", "public_kwh", "depot_cost", "public_cost", "driver_cost", "total_cost",
              "work_min", "driving_min", "charging_min"):
        r[k] = f(r[k])
    r["wait_h"] = (ts(r["started_at"]) - ts(r["created_at"])).total_seconds() / 3600
    r["driver_name"] = " ".join(filter(None, [drivers.get(r["employee_id"], {}).get("first_name"),
                                              drivers.get(r["employee_id"], {}).get("last_name")]))

first_day = min(r["day"] for r in routes)
last_day = max(r["day"] for r in routes)


def totals(rs):
    t = dict(trasy=len(rs), dystans_km=sum(r["km"] for r in rs), energia_kwh=sum(r["kwh"] for r in rs),
             energia_baza_kwh=sum(r["depot_kwh"] for r in rs), energia_publiczna_kwh=sum(r["public_kwh"] for r in rs),
             koszt_energii_baza_pln=sum(r["depot_cost"] for r in rs),
             koszt_energii_publicznej_pln=sum(r["public_cost"] for r in rs),
             koszt_kierowcow_pln=sum(r["driver_cost"] for r in rs), koszt_calkowity_pln=sum(r["total_cost"] for r in rs),
             czas_pracy_h=sum(r["work_min"] for r in rs) / 60, czas_jazdy_h=sum(r["driving_min"] for r in rs) / 60,
             czas_ladowania_h=sum(r["charging_min"] for r in rs) / 60,
             trasy_z_ladowaniem_publicznym=sum(1 for r in rs if r["public_kwh"] > 0))
    t["koszt_energii_pln"] = t["koszt_energii_baza_pln"] + t["koszt_energii_publicznej_pln"]
    t["koszt_na_km_pln"] = t["koszt_calkowity_pln"] / t["dystans_km"] if t["dystans_km"] else 0
    t["energia_na_100km_kwh"] = 100 * t["energia_kwh"] / t["dystans_km"] if t["dystans_km"] else 0
    t["sredni_koszt_trasy_pln"] = t["koszt_calkowity_pln"] / len(rs) if rs else 0
    t["sredni_dystans_trasy_km"] = t["dystans_km"] / len(rs) if rs else 0
    t["sredni_czas_oczekiwania_zlecenia_h"] = sum(r["wait_h"] for r in rs) / len(rs) if rs else 0
    return {k: (r2(v) if isinstance(v, float) else v) for k, v in t.items()}


def in_range(a, b):
    return [r for r in routes if a <= r["day"] <= b]


periods = {}
for days in (7, 30, 90, 180):
    start = last_day - timedelta(days=days - 1)
    prev_end = start - timedelta(days=1)
    prev_start = prev_end - timedelta(days=days - 1)
    cur = totals(in_range(start, last_day))
    entry = {"od": start.isoformat(), "do": last_day.isoformat(), "dni": days, "wyniki": cur}
    if prev_start >= first_day:
        prev = totals(in_range(prev_start, prev_end))
        entry["poprzedni_okres"] = {"od": prev_start.isoformat(), "do": prev_end.isoformat(), "wyniki": prev}
        entry["zmiana_procent"] = {k: r2(100 * (cur[k] - prev[k]) / prev[k]) for k in cur
                                   if isinstance(prev[k], (int, float)) and prev[k]}
    else:
        entry["poprzedni_okres"] = None
        entry["uwaga"] = "Brak porównania: poprzedni okres wypada przed początkiem symulacji (brak danych)."
    periods[f"{days}_dni"] = entry

# Kierowcy
by_driver = defaultdict(list)
for r in routes:
    by_driver[r["employee_id"]].append(r)
driver_rows = []
over_10h = 0
driver_days_total = 0
for emp, rs in sorted(by_driver.items(), key=lambda kv: int(kv[0])):
    t = totals(rs)
    per_day = defaultdict(list)
    for r in rs:
        per_day[ts(r["finished_at"]).date()].append(r)
    spans = [(max(ts(x["finished_at"]) for x in d) - min(ts(x["started_at"]) for x in d)).total_seconds() / 3600
             for d in per_day.values()]
    over_10h += sum(1 for s in spans if s > 10)
    driver_days_total += len(spans)
    base = Counter(r["base"] for r in rs).most_common(1)[0][0]
    driver_rows.append([emp, rs[0]["driver_name"], base, t["trasy"], len(per_day), t["dystans_km"], t["czas_pracy_h"],
                        t["czas_jazdy_h"], t["czas_ladowania_h"], r2(t["czas_pracy_h"] / len(per_day)),
                        r2(sum(spans) / len(spans)), r2(max(spans)), t["koszt_kierowcow_pln"], t["koszt_energii_pln"],
                        t["koszt_calkowity_pln"]])
write_csv("kierowcy.csv", ["id_kierowcy", "kierowca", "baza", "trasy", "dni_pracy", "dystans_km", "czas_pracy_h",
                           "czas_jazdy_h", "czas_ladowania_h", "sredni_czas_tras_na_dzien_h",
                           "sredni_dzien_od_wyjazdu_do_powrotu_h", "najdluzszy_dzien_h", "koszt_kierowcy_pln",
                           "koszt_energii_pln", "koszt_calkowity_pln"], driver_rows)

# Pojazdy
by_vehicle = defaultdict(list)
for r in routes:
    by_vehicle[r["vehicle_id"]].append(r)
vehicle_rows = []
for v in vehicles:
    rs = by_vehicle.get(v["id"], [])
    t = totals(rs)
    vehicle_rows.append([v["registration_number"], TYPE_NAMES.get(v["vehicle_type"], v["vehicle_type"]), v["model"],
                         v["current_base"], f(v["battery_capacitykwh"]), f(v["consumptionkwh_per_km"]),
                         f(v["max_charging_powerkw"]), t["trasy"], t["dystans_km"], t["energia_kwh"],
                         t["energia_na_100km_kwh"], t["energia_publiczna_kwh"], t["koszt_energii_pln"],
                         t["koszt_kierowcow_pln"], t["koszt_calkowity_pln"], t["koszt_na_km_pln"],
                         r2(f(v["total_mileage"]))])
write_csv("pojazdy.csv", ["rejestracja", "klasa", "model", "baza", "bateria_kwh", "zuzycie_kwh_na_km",
                          "max_moc_ladowania_kw", "trasy", "dystans_km", "energia_kwh", "energia_na_100km_kwh",
                          "energia_publiczna_kwh", "koszt_energii_pln", "koszt_kierowcow_pln", "koszt_calkowity_pln",
                          "koszt_na_km_pln", "przebieg_licznika_km"], vehicle_rows)

# Klasy
type_rows = []
types_summary = {}
for vt in ("OSOBOWY", "MALY_DOSTAWCZAK", "DUZY_DOSTAWCZAK"):
    rs = [r for r in routes if r["vehicle_type"] == vt]
    t = totals(rs)
    n = sum(1 for v in vehicles if v["vehicle_type"] == vt)
    types_summary[TYPE_NAMES[vt]] = dict(pojazdy=n, **t)
    type_rows.append([TYPE_NAMES[vt], n, t["trasy"], t["dystans_km"], t["energia_kwh"], t["energia_na_100km_kwh"],
                      t["energia_publiczna_kwh"], t["trasy_z_ladowaniem_publicznym"], t["koszt_energii_pln"],
                      t["koszt_kierowcow_pln"], t["koszt_calkowity_pln"], t["koszt_na_km_pln"],
                      t["sredni_koszt_trasy_pln"], t["sredni_dystans_trasy_km"]])
write_csv("klasy_pojazdow.csv", ["klasa", "pojazdy", "trasy", "dystans_km", "energia_kwh", "energia_na_100km_kwh",
                                 "energia_publiczna_kwh", "trasy_z_ladowaniem_publicznym", "koszt_energii_pln",
                                 "koszt_kierowcow_pln", "koszt_calkowity_pln", "koszt_na_km_pln",
                                 "sredni_koszt_trasy_pln", "sredni_dystans_trasy_km"], type_rows)

# Bazy
base_rows = []
for base in sorted({r["base"] for r in routes}):
    t = totals([r for r in routes if r["base"] == base])
    base_rows.append([base, t["trasy"], t["dystans_km"], t["energia_kwh"], t["koszt_energii_pln"],
                      t["koszt_kierowcow_pln"], t["koszt_calkowity_pln"], t["sredni_czas_oczekiwania_zlecenia_h"]])
write_csv("bazy.csv", ["baza", "trasy", "dystans_km", "energia_kwh", "koszt_energii_pln", "koszt_kierowcow_pln",
                       "koszt_calkowity_pln", "sredni_czas_oczekiwania_zlecenia_h"], base_rows)

# Dni
created_per_day = Counter(ts(r["created_at"]).date() for r in routes)
daily_rows = []
d = first_day
WEEKDAYS = ["pon", "wt", "śr", "czw", "pt", "sob", "niedz"]
while d <= last_day:
    t = totals(in_range(d, d))
    daily_rows.append([d.isoformat(), WEEKDAYS[d.weekday()], created_per_day.get(d, 0), t["trasy"], t["dystans_km"],
                       t["energia_kwh"], t["koszt_energii_pln"], t["koszt_kierowcow_pln"], t["koszt_calkowity_pln"],
                       t["sredni_czas_oczekiwania_zlecenia_h"]])
    d += timedelta(days=1)
write_csv("koszty_dzienne.csv", ["data", "dzien_tygodnia", "przyjete_zlecenia_zrealizowane_pozniej",
                                 "zakonczone_trasy", "dystans_km", "energia_kwh", "koszt_energii_pln",
                                 "koszt_kierowcow_pln", "koszt_calkowity_pln", "sredni_czas_oczekiwania_zlecenia_h"],
          daily_rows)

# Miesiące (oczekiwanie zleceń)
monthly = defaultdict(list)
for r in routes:
    monthly[ts(r["started_at"]).strftime("%Y-%m")].append(r)
monthly_wait = {m: r2(sum(x["wait_h"] for x in rs) / len(rs)) for m, rs in sorted(monthly.items())}

# Trasy
write_csv("trasy.csv", ["id", "data_rozliczenia", "baza", "id_kierowcy", "kierowca", "rejestracja", "klasa",
                        "adres_docelowy", "przyjecie_zlecenia", "wyjazd", "dojazd", "powrot", "oczekiwanie_h",
                        "dystans_km", "energia_kwh", "energia_baza_kwh", "energia_publiczna_kwh",
                        "postoje_ladowania", "koszt_energii_baza_pln", "koszt_energii_publicznej_pln",
                        "czas_pracy_min", "czas_jazdy_min", "czas_ladowania_min", "koszt_kierowcy_pln",
                        "koszt_calkowity_pln"],
          [[r["id"], r["day"].isoformat(), r["base"], r["employee_id"], r["driver_name"], r["reg"],
            TYPE_NAMES.get(r["vehicle_type"], r["vehicle_type"]), r["end_address"], r["created_at"][:16],
            r["started_at"][:16], (r["arrived_at"] or "")[:16], (r["finished_at"] or "")[:16], r2(r["wait_h"]),
            r2(r["km"]), r2(r["kwh"]), r2(r["depot_kwh"]), r2(r["public_kwh"]), r["stops"], r2(r["depot_cost"]),
            r2(r["public_cost"]), r2(r["work_min"]), r2(r["driving_min"]), r2(r["charging_min"]),
            r2(r["driver_cost"]), r2(r["total_cost"])] for r in routes])

summary = {
    "zakres_symulacji": {"od": first_day.isoformat(), "do": last_day.isoformat(),
                         "dni": (last_day - first_day).days + 1},
    "flota": {"pojazdy": len(vehicles), "kierowcy_z_trasami": len(by_driver), "bazy": len({r['base'] for r in routes})},
    "okresy": periods,
    "klasy_pojazdow_180_dni": types_summary,
    "kierowcy": {"dni_pracy_kierowcow": driver_days_total, "dni_dluzsze_niz_10h": over_10h},
    "sredni_czas_oczekiwania_zlecenia_wg_miesiaca_wyjazdu_h": monthly_wait,
    "zdarzenia": {**counts, "zgloszenia": {x["type"]: int(x["n"]) for x in reports},
                  "powiadomienia_kierowcow": {x["type"]: int(x["n"]) for x in notifications},
                  "zadania_ladowania": {x["status"]: int(x["n"]) for x in tasks}},
}
with open(f"{OUT}/podsumowanie.json", "w", encoding="utf-8") as fh:
    json.dump(summary, fh, ensure_ascii=False, indent=2)
print(json.dumps(summary, ensure_ascii=False, indent=1))
