"""Tworzy arkusz Excel z wynikami testów automatycznych i pokryciem kodu.

Użycie (z katalogu projektu, po `gradlew test`):
    python wyniki_testow/eksport_wynikow_testow.py
Wejście: build/test-results/test/*.xml (JUnit) i build/reports/jacoco/test/jacocoTestReport.csv (JaCoCo).
Wyjście: wyniki_testow/wyniki_testow.xlsx
"""
import csv
import glob
import os
import re
import sys
import xml.etree.ElementTree as ET
from collections import OrderedDict
from datetime import datetime

from openpyxl import Workbook
from openpyxl.styles import Alignment, Border, Font, PatternFill, Side
from openpyxl.utils import get_column_letter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RESULTS = os.path.join(ROOT, "build", "test-results", "test")
JACOCO = os.path.join(ROOT, "build", "reports", "jacoco", "test", "jacocoTestReport.csv")
OUTPUT = os.path.join(ROOT, "wyniki_testow", "wyniki_testow.xlsx")
BASE_PACKAGE = "com.evfleet.systemzarzadzaniaflotaev"

FONT = "Arial"
HEADER_FILL = PatternFill("solid", fgColor="1F4E78")
TOTAL_FILL = PatternFill("solid", fgColor="D9E1F2")
PASS_FILL = PatternFill("solid", fgColor="E2EFDA")
FAIL_FILL = PatternFill("solid", fgColor="F8CBAD")
THIN = Side(style="thin", color="BFBFBF")
BORDER = Border(left=THIN, right=THIN, top=THIN, bottom=THIN)


def kind_of(classname):
    """Zwraca rodzaj testu na podstawie pakietu klasy testowej."""
    if ".controller." in classname:
        return "Integracyjny (API)"
    if classname.endswith("ApplicationTests"):
        return "Uruchomieniowy"
    return "Jednostkowy"


def read_tests():
    """Czyta wyniki JUnit i zwraca listę testów oraz datę wykonania."""
    files = sorted(glob.glob(os.path.join(RESULTS, "TEST-*.xml")))
    if not files:
        sys.exit("Brak wyników testów w build/test-results/test – uruchom najpierw: gradlew test")
    tests, run_at = [], None
    for path in files:
        suite = ET.parse(path).getroot()
        stamp = datetime.fromisoformat(suite.get("timestamp"))
        run_at = stamp if run_at is None or stamp > run_at else run_at
        full_class = suite.find("testcase").get("classname") if suite.find("testcase") is not None else ""
        outer_class = full_class.split("$")[0].rsplit(".", 1)[-1]
        nested = "$" in full_class
        for case in suite.findall("testcase"):
            name = case.get("name")
            match = re.match(r"^(T-[A-Z]+-\d+(?:\.\d+)?):\s*(.*)$", name)
            test_id, description = (match.group(1), match.group(2)) if match else ("", name)
            if case.find("failure") is not None or case.find("error") is not None:
                result = "Niezaliczony"
            elif case.find("skipped") is not None:
                result = "Pominięty"
            else:
                result = "Zaliczony"
            tests.append({
                "id": test_id,
                "kind": kind_of(full_class),
                "class": outer_class,
                "group": suite.get("name") if nested else "",
                "suite": suite.get("name"),
                "description": description,
                "result": result,
                "time": float(case.get("time") or 0),
            })
    tests.sort(key=lambda t: (t["kind"] != "Jednostkowy", t["kind"], id_key(t["id"])))
    return tests, run_at


def id_key(test_id):
    """Zwraca klucz sortowania identyfikatora testu (prefiks, numer, podnumer)."""
    match = re.match(r"T-([A-Z]+)-(\d+)(?:\.(\d+))?", test_id)
    if not match:
        return ("ZZZ", 0, 0)
    return (match.group(1), int(match.group(2)), int(match.group(3) or 0))


def read_coverage():
    """Czyta raport JaCoCo i zwraca wiersze klas z liczbą pokrytych i wszystkich elementów."""
    if not os.path.exists(JACOCO):
        return []
    rows = []
    with open(JACOCO, encoding="utf-8") as handle:
        for row in csv.DictReader(handle):
            package = row["PACKAGE"].replace(BASE_PACKAGE, "").lstrip(".") or "(główny)"
            rows.append({
                "package": package,
                "class": row["CLASS"],
                "lines": (int(row["LINE_COVERED"]), int(row["LINE_MISSED"]) + int(row["LINE_COVERED"])),
                "branches": (int(row["BRANCH_COVERED"]), int(row["BRANCH_MISSED"]) + int(row["BRANCH_COVERED"])),
                "methods": (int(row["METHOD_COVERED"]), int(row["METHOD_MISSED"]) + int(row["METHOD_COVERED"])),
            })
    return rows


def style_header(sheet, row, columns):
    """Formatuje wiersz nagłówka tabeli."""
    for col in range(1, columns + 1):
        cell = sheet.cell(row=row, column=col)
        cell.font = Font(name=FONT, bold=True, color="FFFFFF")
        cell.fill = HEADER_FILL
        cell.alignment = Alignment(horizontal="center", vertical="center", wrap_text=True)
        cell.border = BORDER


def style_body(sheet, first_row, last_row, columns, total_row=None):
    """Nadaje komórkom tabeli czcionkę, ramki i wyróżnia wiersz sumy."""
    for row in range(first_row, last_row + 1):
        for col in range(1, columns + 1):
            cell = sheet.cell(row=row, column=col)
            cell.font = Font(name=FONT, bold=row == total_row)
            cell.border = BORDER
            cell.alignment = Alignment(vertical="center", wrap_text=cell.alignment.wrap_text)
            if row == total_row:
                cell.fill = TOTAL_FILL


def set_widths(sheet, widths):
    """Ustawia szerokości kolumn."""
    for index, width in enumerate(widths, start=1):
        sheet.column_dimensions[get_column_letter(index)].width = width


def title(sheet, text, subtitle):
    """Wpisuje tytuł i podtytuł arkusza."""
    sheet["A1"] = text
    sheet["A1"].font = Font(name=FONT, bold=True, size=14)
    sheet["A2"] = subtitle
    sheet["A2"].font = Font(name=FONT, italic=True, color="595959")


def build_tests_sheet(wb, tests, run_at):
    """Tworzy arkusz z listą wszystkich przypadków testowych."""
    sheet = wb.create_sheet("Testy")
    title(sheet, "Przypadki testowe – wyniki wykonania",
          f"Źródło: raporty JUnit (build/test-results/test), wykonanie {run_at:%d.%m.%Y %H:%M}")
    headers = ["Lp.", "ID", "Rodzaj testu", "Klasa testowa", "Grupa", "Opis przypadku testowego", "Wynik", "Czas [s]"]
    header_row = 4
    for col, text in enumerate(headers, start=1):
        sheet.cell(row=header_row, column=col, value=text)
    style_header(sheet, header_row, len(headers))
    for index, test in enumerate(tests, start=1):
        row = header_row + index
        values = [index, test["id"], test["kind"], test["class"], test["group"], test["description"],
                  test["result"], test["time"]]
        for col, value in enumerate(values, start=1):
            sheet.cell(row=row, column=col, value=value)
        sheet.cell(row=row, column=6).alignment = Alignment(wrap_text=True)
    last = header_row + len(tests)
    style_body(sheet, header_row + 1, last, len(headers))
    for row in range(header_row + 1, last + 1):
        result = sheet.cell(row=row, column=7)
        result.fill = PASS_FILL if result.value == "Zaliczony" else FAIL_FILL
        result.alignment = Alignment(horizontal="center", vertical="center")
        sheet.cell(row=row, column=8).number_format = "0.000"
        sheet.cell(row=row, column=1).alignment = Alignment(horizontal="center", vertical="center")
    sheet.auto_filter.ref = f"A{header_row}:H{last}"
    sheet.freeze_panes = f"A{header_row + 1}"
    set_widths(sheet, [6, 12, 20, 32, 20, 80, 13, 10])
    return sheet, header_row + 1, last


def build_summary_sheet(wb, tests, run_at, first, last, coverage_total_row):
    """Tworzy arkusz z podsumowaniem wyników według klas i rodzajów testów."""
    sheet = wb.active
    sheet.title = "Podsumowanie"
    title(sheet, "System zarządzania flotą EV – wyniki testów automatycznych",
          f"Wykonanie testów: {run_at:%d.%m.%Y %H:%M} · JUnit 5, Mockito, Spring MockMvc, JaCoCo")

    ref = lambda col: f"Testy!${col}${first}:${col}${last}"
    suites = OrderedDict()
    for test in tests:
        suites.setdefault(test["class"], test)

    headers = ["Rodzaj testu", "Klasa testowa", "Testowany element", "Liczba testów", "Zaliczone",
               "Niezaliczone", "Pominięte", "Czas [s]", "Skuteczność"]
    header_row = 4
    for col, text in enumerate(headers, start=1):
        sheet.cell(row=header_row, column=col, value=text)
    style_header(sheet, header_row, len(headers))

    row = header_row
    for name, test in suites.items():
        row += 1
        element = test["suite"] if not test["group"] else "Bezpieczeństwo i walidacja API"
        sheet.cell(row=row, column=1, value=test["kind"])
        sheet.cell(row=row, column=2, value=name)
        sheet.cell(row=row, column=3, value=element)
        sheet.cell(row=row, column=4, value=f'=COUNTIFS({ref("D")},B{row})')
        sheet.cell(row=row, column=5, value=f'=COUNTIFS({ref("D")},B{row},{ref("G")},"Zaliczony")')
        sheet.cell(row=row, column=6, value=f'=COUNTIFS({ref("D")},B{row},{ref("G")},"Niezaliczony")')
        sheet.cell(row=row, column=7, value=f'=COUNTIFS({ref("D")},B{row},{ref("G")},"Pominięty")')
        sheet.cell(row=row, column=8, value=f'=SUMIFS({ref("H")},{ref("D")},B{row})')
        sheet.cell(row=row, column=9, value=f"=IF(D{row}=0,0,E{row}/D{row})")
    total = row + 1
    sheet.cell(row=total, column=1, value="Razem")
    for col in "DEFGH":
        sheet[f"{col}{total}"] = f"=SUM({col}{header_row + 1}:{col}{row})"
    sheet[f"I{total}"] = f"=IF(D{total}=0,0,E{total}/D{total})"
    style_body(sheet, header_row + 1, total, len(headers), total_row=total)
    for r in range(header_row + 1, total + 1):
        sheet[f"H{r}"].number_format = "0.00"
        sheet[f"I{r}"].number_format = "0.0%"
        for col in "DEFG":
            sheet[f"{col}{r}"].alignment = Alignment(horizontal="center", vertical="center")

    # Zestawienie według rodzaju testu
    kinds_row = total + 3
    sheet.cell(row=kinds_row - 1, column=1, value="Według rodzaju testu").font = Font(name=FONT, bold=True, size=12)
    for col, text in enumerate(["Rodzaj testu", "Liczba testów", "Zaliczone", "Skuteczność"], start=1):
        sheet.cell(row=kinds_row, column=col, value=text)
    style_header(sheet, kinds_row, 4)
    kinds = list(OrderedDict.fromkeys(test["kind"] for test in tests))
    for offset, kind in enumerate(kinds, start=1):
        r = kinds_row + offset
        sheet.cell(row=r, column=1, value=kind)
        sheet.cell(row=r, column=2, value=f'=COUNTIFS({ref("C")},A{r})')
        sheet.cell(row=r, column=3, value=f'=COUNTIFS({ref("C")},A{r},{ref("G")},"Zaliczony")')
        sheet.cell(row=r, column=4, value=f"=IF(B{r}=0,0,C{r}/B{r})")
        sheet[f"D{r}"].number_format = "0.0%"
    style_body(sheet, kinds_row + 1, kinds_row + len(kinds), 4)

    # Pokrycie kodu
    if coverage_total_row:
        cov_row = kinds_row + len(kinds) + 3
        sheet.cell(row=cov_row - 1, column=1, value="Pokrycie kodu testami (JaCoCo, cały backend)").font = \
            Font(name=FONT, bold=True, size=12)
        for col, text in enumerate(["Miara", "Pokryte", "Wszystkie", "Pokrycie"], start=1):
            sheet.cell(row=cov_row, column=col, value=text)
        style_header(sheet, cov_row, 4)
        for offset, (label, covered, all_) in enumerate(
                [("Linie kodu", "B", "C"), ("Gałęzie (if/switch)", "E", "F"), ("Metody", "H", "I")], start=1):
            r = cov_row + offset
            sheet.cell(row=r, column=1, value=label)
            sheet.cell(row=r, column=2, value=f"='Pokrycie kodu'!{covered}{coverage_total_row}")
            sheet.cell(row=r, column=3, value=f"='Pokrycie kodu'!{all_}{coverage_total_row}")
            sheet.cell(row=r, column=4, value=f"=IF(C{r}=0,0,B{r}/C{r})")
            sheet[f"D{r}"].number_format = "0.0%"
        style_body(sheet, cov_row + 1, cov_row + 3, 4)

    set_widths(sheet, [22, 32, 42, 13, 11, 13, 11, 10, 12])
    sheet.freeze_panes = f"A{header_row + 1}"


def build_coverage_sheets(wb, coverage):
    """Tworzy arkusze pokrycia kodu według pakietów i klas; zwraca wiersz sumy pakietów."""
    if not coverage:
        return None
    packages = OrderedDict()
    for row in sorted(coverage, key=lambda r: r["package"]):
        totals = packages.setdefault(row["package"], {"lines": [0, 0], "branches": [0, 0], "methods": [0, 0]})
        for key in totals:
            totals[key][0] += row[key][0]
            totals[key][1] += row[key][1]

    headers = ["Pakiet", "Linie pokryte", "Linie razem", "Pokrycie linii", "Gałęzie pokryte", "Gałęzie razem",
               "Pokrycie gałęzi", "Metody pokryte", "Metody razem", "Pokrycie metod"]

    def fill(sheet, rows, label_values, with_total):
        """Wpisuje wiersze pokrycia z formułami procentów i opcjonalną sumą."""
        header_row = 4
        for col, text in enumerate(headers, start=1):
            sheet.cell(row=header_row, column=col, value=text)
        style_header(sheet, header_row, len(headers))
        r = header_row
        for labels, data in zip(label_values, rows):
            r += 1
            for col, value in enumerate(labels, start=1):
                sheet.cell(row=r, column=col, value=value)
            start = len(labels) + 1
            for block, key in enumerate(["lines", "branches", "methods"]):
                c = start + block * 3
                covered, all_ = get_column_letter(c), get_column_letter(c + 1)
                sheet.cell(row=r, column=c, value=data[key][0])
                sheet.cell(row=r, column=c + 1, value=data[key][1])
                sheet.cell(row=r, column=c + 2, value=f'=IF({all_}{r}=0,"-",{covered}{r}/{all_}{r})')
        last = r
        total = None
        if with_total:
            total = last + 1
            sheet.cell(row=total, column=1, value="Razem (backend)")
            for c in range(2, len(headers) + 1):
                letter = get_column_letter(c)
                if headers[c - 1].startswith("Pokrycie"):
                    covered, all_ = get_column_letter(c - 2), get_column_letter(c - 1)
                    sheet.cell(row=total, column=c, value=f'=IF({all_}{total}=0,"-",{covered}{total}/{all_}{total})')
                else:
                    sheet.cell(row=total, column=c, value=f"=SUM({letter}{header_row + 1}:{letter}{last})")
        style_body(sheet, header_row + 1, total or last, len(headers), total_row=total)
        for row in range(header_row + 1, (total or last) + 1):
            for c, text in enumerate(headers, start=1):
                if text.startswith("Pokrycie"):
                    sheet.cell(row=row, column=c).number_format = "0.0%"
                    sheet.cell(row=row, column=c).alignment = Alignment(horizontal="center")
        sheet.freeze_panes = f"B{header_row + 1}"
        return total

    sheet = wb.create_sheet("Pokrycie kodu")
    title(sheet, "Pokrycie kodu testami – według pakietów",
          "Źródło: JaCoCo (build/reports/jacoco/test/jacocoTestReport.csv); liczby to linie/gałęzie/metody kodu backendu")
    total_row = fill(sheet, list(packages.values()), [[name] for name in packages], True)
    set_widths(sheet, [22, 13, 12, 13, 15, 14, 14, 14, 13, 14])

    classes = wb.create_sheet("Pokrycie – klasy")
    title(classes, "Pokrycie kodu testami – według klas",
          "Źródło: JaCoCo; klasy posortowane według pakietu i pokrycia linii")
    ordered = sorted(coverage, key=lambda r: (r["package"], -(r["lines"][0] / r["lines"][1] if r["lines"][1] else 0)))
    headers.insert(1, "Klasa")
    fill(classes, ordered, [[r["package"], r["class"]] for r in ordered], False)
    classes.auto_filter.ref = f"A4:{get_column_letter(len(headers))}{4 + len(ordered)}"
    set_widths(classes, [18, 42, 13, 12, 13, 15, 14, 14, 14, 13, 14])
    return total_row


def main():
    """Buduje i zapisuje arkusz wyników testów."""
    tests, run_at = read_tests()
    coverage = read_coverage()
    wb = Workbook()
    tests_sheet, first, last = build_tests_sheet(wb, tests, run_at)
    coverage_total_row = build_coverage_sheets(wb, coverage)
    build_summary_sheet(wb, tests, run_at, first, last, coverage_total_row)
    wb.move_sheet("Podsumowanie", offset=-wb.index(wb["Podsumowanie"]))
    wb.active = 0
    wb.save(OUTPUT)
    print(f"Zapisano {OUTPUT}: {len(tests)} testów, {len(coverage)} klas w raporcie pokrycia")


if __name__ == "__main__":
    main()
