# 🌱 ImportGuard

**Catch bad data before it reaches your ERP.**

ImportGuard is a small command-line tool that checks product import files before you import them. Give it a file, in almost any format, and it works out which columns hold the product code, name, price and unit. It then reports every problem with its row number and column, so you can fix the file *before* the import fails or, worse, succeeds with bad data.

It comes from real ERP data-import work: duplicate product codes, missing names, zero or negative prices, unknown units and impossible dates cause most failed or corrupted imports.

- Java 17, **no runtime dependencies**
- Reads **CSV, TXT, TSV, Excel `.xlsx` and JSON**, and detects the delimiter and encoding automatically
- **Auto mode:** detects the code, name, price, unit, quantity and date columns from headers in English, German or Romanian, or from the values alone
- **Rules mode:** a plain-text rules file for exact control, with no code needed
- Clear console output and an optional CSV report
- Exit code `0` (clean), `1` (errors found) or `2` (usage or read error), so it works in scripts and CI

---

## Contents

- [How it works](#how-it-works)
- [Supported file formats](#supported-file-formats)
- [Column detection](#column-detection)
- [Requirements](#requirements)
- [Build](#build)
- [Run](#run)
- [Sample output](#sample-output)
- [Rules file reference](#rules-file-reference)
- [Tips for Windows](#tips-for-windows)
- [Project structure](#project-structure)
- [Architecture & design patterns](#architecture--design-patterns)
- [Limitations](#limitations)

---

## How it works

```
 file ──► read ──► detect columns ──► build rules ──► validate ──► report
          (format,   (auto mode only)  (default rules    (row by row)  (console,
          encoding,                     or your rules                   CSV, exit code)
          delimiter)                    file)
```

1. **Read.** The format comes from the file extension. If the extension is unknown, ImportGuard checks the content instead. For text files it detects the encoding and the delimiter. Every format becomes the same in-memory table of headers and rows. *(`io`: `TableReader` → `TableFormatFactory` → a `TableFormat` strategy)*
2. **Detect columns** *(auto mode)*. Each column gets a score for each role (code, name, price, unit, quantity, valid_from), based on its header and its values. The best matches win, and one column never gets two roles. See [Column detection](#column-detection). *(`detection`: `ColumnDetector` → `ColumnMapping`)*
3. **Build rules.** In auto mode, sensible default rules are created from the detected columns. In rules mode, your rules file is loaded instead. *(`config`: `DefaultRulesFactory` or `RulesFileParser` → `Config`)*
4. **Validate.** Every rule is checked row by row. Each problem becomes an *issue* with a row, column, level (`ERROR` or `WARNING`) and message. *(`validation`: `RuleSetFactory` turns the `Config` into `ValidationRule` strategies that `Validator` runs)*
5. **Report.** Issues are printed to the console and, optionally, written to a CSV report. The exit code tells scripts whether the file passed. *(`view`: `ConsoleReportView`, `CsvReportWriter`; `controller`: exit code)*

The whole flow is driven by `ImportGuardController`, which receives the parsed command line (`CliOptions`) and talks to the user only through the `ReportView` interface. See [Architecture & design patterns](#architecture--design-patterns).

Row numbers match what you see in a spreadsheet. When the file has a header, the header is row 1 and the first data row is row 2. Blank lines are skipped but still counted, so the numbers stay correct.

---

## Supported file formats

| Format | Extensions | Details |
|---|---|---|
| Delimited text | `.csv`, `.txt` | Delimiter auto-detected among `,` `;` tab and `\|`. Quoted fields may contain delimiters, line breaks and doubled quotes (`""`) |
| Tab-separated | `.tsv`, `.tab` | Tab delimiter |
| Excel workbook | `.xlsx`, `.xlsm` | First sheet only. Shared and inline strings, numbers, booleans and cached formula results are read. Cells formatted as dates become `yyyy-MM-dd`. Read with the JDK only (zip + XML), no Apache POI |
| JSON | `.json` | An array of objects, `[{"sku": "A-1", ...}, ...]`, or an object containing one, such as `{"products": [...]}`. Columns are the union of all keys |
| Old Excel | `.xls` | **Not supported.** Open the file in Excel and save it as `.xlsx` or as *CSV UTF-8* |

**Unknown extensions** are identified from the content. A zip signature means `.xlsx`, a leading `[` or `{` means JSON, and anything else is read as delimited text.

**Encoding** (text and JSON files):

1. A byte order mark (BOM) wins: UTF-8, UTF-16 LE or UTF-16 BE.
2. Otherwise, if the bytes are valid UTF-8, the file is read as UTF-8.
3. Otherwise it is read as **Windows-1252**, the usual encoding of CSV files saved by Excel on Western European Windows. Characters such as ü, ß, é and Ø come through correctly.

**Delimiter detection:** ImportGuard counts each candidate delimiter, ignoring any inside quotes, on the first 50 lines. It picks the one that gives the most consistent number of fields per line. That is why `12,90` in a `;` file does not fool it.

**Header detection:** the first row is treated as a header unless it looks like data, meaning it contains a number, a date or a unit of measure and no known header word. A file without a header gets the column names `Column 1`, `Column 2`, and so on.

**Numbers** are read leniently. These all work: `12.90`, `12,90`, `1.234,56`, `1,234.56`, `1 234,56`, `12,90 €` and `EUR 12.90`. A single comma is treated as a decimal comma.

---

## Column detection

Auto mode looks for six roles:

| Role | Needed? | Examples of recognised headers (EN / DE / RO) |
|---|---|---|
| `code` | yes | code, product code, SKU, item no, article number, EAN / Artikelnummer, Art.-Nr., Materialnummer / cod, cod produs, cod articol |
| `name` | yes | name, description, title / Bezeichnung, Artikelbezeichnung, Beschreibung / denumire, nume, descriere |
| `price` | yes | price, unit price, net price, cost, value / Preis, Preis netto, Einzelpreis, Stückpreis, Wert / preț, preț unitar, valoare |
| `unit` | yes (warning) | unit, UoM, unit of measure / Einheit, ME, Mengeneinheit / UM, U.M., unitate de măsură |
| `quantity` | optional | qty, quantity, stock / Menge, Anzahl, Bestand / cantitate, stoc |
| `valid_from` | optional | valid from, start date, date / Gültig ab, Datum / valabil de la, data |

### Step 1: header score

Headers are normalised before comparison: lower case, accents removed (`Preț` → `pret`, `Gültig` → `gultig`, `ß` → `ss`), camelCase split (`unitPrice` → `unit price`) and punctuation turned into spaces (`Art.-Nr.` → `art nr`).

| Match | Score | Example |
|---|---|---|
| Exact synonym | 0.95 | `Denumire` = `denumire` |
| Whole word inside the header | 0.85 | `Preis (brutto)` contains `preis` |
| Inside a German compound word | 0.75 | `Aktionspreis` contains `preis` |
| Weak synonym (ambiguous word) | 0.60 | `Artikel`, `Product`, `Amount` |

When two synonyms match, the longer one wins, so `Mengeneinheit` is a unit, not a quantity (`menge`).

### Step 2: content check

The values confirm or contradict the header. A match that fits the content gets +0.05; one that clearly does not fit is halved. For example, a column headed "Price" that is mostly text drops from 0.95 to about 0.48.

### Step 3: content score (no header needed)

The values alone can also suggest a role, with a score of at most 0.70:

| Content | Suggests |
|---|---|
| Mostly dates | `valid_from` |
| Mostly known units of measure (PCE, PC, EA, KG, KGM, MTR, M, L, LTR, BOX, SET, Stk, buc, ...) | `unit` |
| Mostly numbers with decimals | `price` |
| Mostly whole numbers | `quantity` |
| Short, unique values without spaces (e.g. `P-1040`, long numeric EANs) | `code` |
| Longer text with spaces | `name` |

This is how a file without headers, or with headers like `f1, f2, f3`, can still be checked.

### Step 4: assignment

The highest-scoring (role, column) pair is assigned first, then the next highest, and so on. A column never gets two roles, and pairs below 0.35 are ignored. Each detected role is printed with its **confidence** and the **reason** for the match.

If a guess is wrong, override it with `--map`:

```powershell
java -jar target\importguard-0.1.0.jar export.csv --map "price=Preis netto" --map unit=ME
```

`--map` takes the role and then the header. The header match ignores case and accents, and `#3` (the 3rd column) or a spreadsheet letter such as `C` also works. Role aliases are accepted: `qty`, `uom`, `date` and `sku`.

### Default rules in auto mode

| Role | Check | Level |
|---|---|---|
| code | required, unique | ERROR |
| name | required | ERROR |
| price | required, a number greater than 0 | ERROR |
| quantity | a number, not negative | ERROR |
| unit | present and a known unit of measure | WARNING |
| valid_from | a real date in the pattern most of the column uses (`yyyy-MM-dd`, `dd.MM.yyyy`, `dd/MM/yyyy`, `MM/dd/yyyy`, ...) | ERROR |

If code, name or price cannot be found at all, ImportGuard reports an error that tells you which `--map` to add.

---

## Requirements

- **JDK 17 or newer** (check with `java -version` and `javac -version`)
- **Maven 3.8+** to build (tested with 3.8.7 and 3.9.11)

> On Windows, make sure `JAVA_HOME` points to JDK 17 and that `mvn -v` reports Java 17. If it reports Java 8, the build fails with "invalid target release: 17".

---

## Build

```bash
mvn clean package
```

This compiles the code, runs the 22 JUnit 5 tests and creates `target/importguard-0.1.0.jar`.

---

## Run

### Auto mode: just give it a file

```bash
java -jar target/importguard-0.1.0.jar <file>
```

```powershell
java -jar target\importguard-0.1.0.jar examples\produse.csv
java -jar target\importguard-0.1.0.jar examples\artikel_de.csv
java -jar target\importguard-0.1.0.jar examples\products.xlsx
java -jar target\importguard-0.1.0.jar examples\products.json
java -jar target\importguard-0.1.0.jar examples\no_header.txt
```

### Rules mode: your own rules

```bash
java -jar target/importguard-0.1.0.jar <file> <rules-file> [--report issues.csv]
```

```powershell
java -jar target\importguard-0.1.0.jar examples\products.csv examples\products.rules
```

Rules mode works with every supported format, including `.xlsx` and `.json`.

### From auto mode to a rules file

Let ImportGuard write a starting rules file, adjust it, then use it from then on:

```powershell
java -jar target\importguard-0.1.0.jar export.xlsx --suggest-rules export.rules
notepad export.rules
java -jar target\importguard-0.1.0.jar export.xlsx export.rules
```

### Options

| Argument | Meaning |
|---|---|
| `<file>` | The file to check (`.csv`, `.txt`, `.tsv`, `.xlsx`, `.json`) |
| `<rules-file>` | Optional. With a rules file you get rules mode; without one you get auto mode |
| `--map role=Header` | Auto mode. Force the column for a role. Can be repeated |
| `--suggest-rules <file>` | Auto mode. Write a rules file based on the detected columns |
| `--report <file.csv>` | Also write all issues to a CSV report (UTF-8 with BOM, so Excel opens it correctly) |
| `-h`, `--help` | Show help |

### Exit codes

| Code | Meaning |
|---|---|
| `0` | No errors (warnings may be present) |
| `1` | One or more errors found |
| `2` | Usage error, or the file could not be read (not found, `.xls`, invalid rules, ...) |

In PowerShell, check it with `$LASTEXITCODE`. In bash, use `echo $?`.

---

## Sample output

The output below comes from real runs of the jar on the bundled examples.

### Auto mode: German file, `;`, decimal commas, Windows-1252

`examples/artikel_de.csv` (saved by Excel as Windows-1252):

```csv
Artikelnummer;Bezeichnung;Preis netto;Menge;ME;Gültig ab
A-2001;Sechskantschraube M8;0,35;1200;Stk;01.01.2025
A-2002;Unterlegscheibe Stahl;0,08;5000;Stk;01.01.2025
A-2003;Kupferrohr 15 mm;12,90;80;m;15.02.2025
A-2004;Kabelbinder 200 mm;0,00;900;Stk;01.03.2025
A-2005;Holzschraube 4x40;0,11;3000;Gebinde;01.03.2025
A-2006;Dübel Ø 8 mm;0,05;10000;Stk;01.03.2025
```

```text
> java -jar target\importguard-0.1.0.jar examples\artikel_de.csv
ImportGuard 0.1.0
File:    artikel_de.csv
Format:  CSV, delimiter ';' (auto-detected), encoding Windows-1252, header row: yes
Rows:    6 data rows, 6 columns
Rules:   automatic (no rules file)

Detected columns
  Role        Column         Confidence  Reason
  code        Artikelnummer  96%         header "Artikelnummer" matches "artikelnummer"
  name        Bezeichnung    96%         header "Bezeichnung" matches "bezeichnung"
  price       Preis netto    100%        header "Preis netto" matches "preis netto", values 100% numeric
  unit        ME             100%        header "ME" matches "me", values 83% known units
  quantity    Menge          100%        header "Menge" matches "menge", values 100% numeric
  valid_from  Gültig ab      100%        header "Gültig ab" matches "gultig ab", values 100% dates

Issues
  Row  Column       Level    Problem
  5    Preis netto  ERROR    Must be positive ('0,00')
  6    ME           WARNING  'Gebinde' is not a recognised value (expected e.g. PCE, PC, PCS, EA, EACH, ST, STK, STCK, ...)

Found 1 error and 1 warning.
```

Exit code: `1`.

### Auto mode: Romanian file

`examples/produse.csv`:

```csv
Cod produs;Denumire;Preț unitar;Cantitate;UM;Valabil de la
RO-100;Șurub hexagonal M8;0,35;1200;buc;01.01.2025
RO-101;Șaibă oțel;0,08;5000;buc;01.01.2025
RO-102;Țeavă cupru 15 mm;12,90;80;m;15.02.2025
RO-103;Cablu electric 3x1,5;4,20;-10;m;15.02.2025
RO-104;Vopsea albă 2,5 L;"89,90";15;flacon;01.03.2025
RO-102;Țeavă cupru 22 mm;18,40;45;m;31.02.2025
RO-105;;1.250,00;2;set;01.03.2025
```

```text
> java -jar target\importguard-0.1.0.jar examples\produse.csv
ImportGuard 0.1.0
File:    produse.csv
Format:  CSV, delimiter ';' (auto-detected), encoding UTF-8, header row: yes
Rows:    7 data rows, 6 columns
Rules:   automatic (no rules file)

Detected columns
  Role        Column         Confidence  Reason
  code        Cod produs     96%         header "Cod produs" matches "cod produs"
  name        Denumire       96%         header "Denumire" matches "denumire"
  price       Preț unitar    100%        header "Preț unitar" matches "pret unitar", values 100% numeric
  unit        UM             100%        header "UM" matches "um", values 86% known units
  quantity    Cantitate      100%        header "Cantitate" matches "cantitate", values 100% numeric
  valid_from  Valabil de la  100%        header "Valabil de la" matches "valabil de la", values 86% dates

Issues
  Row  Column         Level    Problem
  5    Cantitate      ERROR    Must not be negative ('-10')
  6    UM             WARNING  'flacon' is not a recognised value (expected e.g. PCE, PC, PCS, EA, EACH, ST, STK, STCK, ...)
  7    Cod produs     ERROR    Duplicate value 'RO-102' (first seen in row 4)
  7    Valabil de la  ERROR    '31.02.2025' is not a valid dd.MM.yyyy date
  8    Denumire       ERROR    Required value is missing

Found 4 errors and 1 warning.
```

The output also shows that `"89,90"` (quoted) and `1.250,00` (thousands separator) are read as valid prices, and that the impossible date 31 February is rejected.

### Auto mode: no header at all

`examples/no_header.txt` is pipe-separated and has no header row:

```text
> java -jar target\importguard-0.1.0.jar examples\no_header.txt
ImportGuard 0.1.0
File:    no_header.txt
Format:  TXT, delimiter '|' (auto-detected), encoding UTF-8, header row: no (columns named Column 1, Column 2, ...)
Rows:    5 data rows, 6 columns
Rules:   automatic (no rules file)

Detected columns
  Role        Column    Confidence  Reason
  code        Column 1  70%         content: 100% unique short codes
  name        Column 2  70%         content: free text, average length 17
  price       Column 3  70%         content: 100% numeric, 100% with decimals
  unit        Column 5  70%         content: 100% known units of measure
  quantity    Column 4  70%         content: 100% numeric, 100% whole numbers
  valid_from  Column 6  70%         content: 100% dates

No issues found. The file is clean.
```

### Rules mode: the original example

`examples/products.csv`:

```csv
product_code,name,price,quantity,unit,valid_from
P-1040,Hex bolt M8,0.35,1200,PCE,2025-01-01
P-1041,Steel washer,0.08,5000,PCE,2025-01-01
P-1042,Copper pipe 15mm,12.90,80,MTR,2025-02-15
P-1042,Copper pipe 22mm,18.40,45,MTR,2025-02-15
P-1043,,4.50,200,PCE,2025-03-01
P-1044,Cable tie 200mm,-0.02,900,PCE,2025-03-01
P-1045,Wood screw 4x40,0.11,3000,BOX,15/03/2025
```

```text
> java -jar target\importguard-0.1.0.jar examples\products.csv examples\products.rules --report issues.csv
ImportGuard 0.1.0
File:    products.csv
Format:  CSV, delimiter ',' (from rules), encoding UTF-8, header row: yes
Rows:    7 data rows, 6 columns
Rules:   products.rules

Issues
  Row  Column        Level  Problem
  5    product_code  ERROR  Duplicate value 'P-1042' (first seen in row 4)
  6    name          ERROR  Required value is missing
  7    price         ERROR  Must be positive ('-0.02')
  8    unit          ERROR  'BOX' is not an allowed value (allowed: PCE, MTR, KGM)
  8    valid_from    ERROR  '15/03/2025' is not a valid yyyy-MM-dd date

Found 5 errors and 0 warnings.
Report written to issues.csv
```

`issues.csv`:

```csv
row,column,severity,message
5,product_code,ERROR,Duplicate value 'P-1042' (first seen in row 4)
6,name,ERROR,Required value is missing
7,price,ERROR,Must be positive ('-0.02')
8,unit,ERROR,"'BOX' is not an allowed value (allowed: PCE, MTR, KGM)"
8,valid_from,ERROR,'15/03/2025' is not a valid yyyy-MM-dd date
```

In auto mode the same file gives 4 errors. `BOX` is a known unit of measure, so only the strict `allowed.unit=PCE,MTR,KGM` rule in `products.rules` rejects it.

---

## Rules file reference

A simple `key=value` text file. Lines starting with `#` are comments.

```properties
delimiter=,
required=product_code,name,price
unique=product_code
number.price=positive
number.quantity=nonNegative
date.valid_from=yyyy-MM-dd
allowed.unit=PCE,MTR,KGM
```

| Rule | What it checks |
|---|---|
| `delimiter=` | Column separator: `,` `;` `\|` or `tab`. Leave it out (or use `auto`) to auto-detect |
| `header=` | `true` (default): the first row is a header. `false`: no header, so columns are `Column 1`, `Column 2`, .... `auto`: detect |
| `required=a,b,c` | These columns must exist, and the values must not be empty |
| `unique=a` | No duplicate values in this column |
| `number.<column>=positive` | Must be a number greater than 0 |
| `number.<column>=nonNegative` | Must be a number greater than or equal to 0 |
| `number.<column>=any` | Must be a number |
| `date.<column>=<pattern>` | Must be a real date in this format (e.g. `yyyy-MM-dd`, `dd.MM.yyyy`). Impossible dates such as `2025-02-30` are rejected |
| `allowed.<column>=A,B,C` | Value must be one of the listed values (exact match) |
| `warn.required=a,b` | Like `required`, but reported as a **warning** |
| `warn.allowed.<column>=A,B,C` | Like `allowed`, but a **warning**, ignoring case, dots and accents (`Stk.` matches `STK`) |

- Column names must match the file header **exactly**, including case and spaces (`number.Preis netto=positive` is fine).
- Numbers accept decimal commas and thousands separators, as described in [Supported file formats](#supported-file-formats).
- Unknown keys are reported with their line number, so a typo such as `requird=` does not silently disable a check.
- Rules files may be UTF-8 or Windows-1252, so headers such as `Gültig ab` work either way.

---

## Tips for Windows

- **Building:** `mvn -v` must show Java 17. If it shows another version, set `JAVA_HOME` to the JDK 17 folder and open a new terminal.
- **Special characters in the console:** if `Preț` or `Gültig` look garbled in PowerShell, run `chcp 65001` once, or use Windows Terminal. The files themselves are read correctly either way, so only the display is affected.
- **Hidden extensions:** Windows may hide a double extension such as `products.rules.txt` or `products.rules.properties`. Enable *View → File name extensions* in File Explorer, or rename the file:
  ```powershell
  Rename-Item examples\products.rules.properties examples\products.rules
  ```
- **Headers with spaces in `--map`:** put the whole argument in quotes, for example `--map "price=Preis netto"`.
- **Excel files:** `.xlsx` can be checked directly. Old `.xls` cannot: use *File → Save As → Excel Workbook (.xlsx)* or *CSV UTF-8*.
- **Use in CI:** run the jar in a pipeline step. Exit code `1` fails the build when a data file has errors; warnings alone do not.

---

## Project structure

```
importguard/
├── pom.xml
├── README.md
├── examples/
│   ├── products.csv        # original English example (5 issues in rules mode)
│   ├── products.rules      # rules for products.csv
│   ├── produse.csv         # Romanian headers, ';', decimal commas
│   ├── artikel_de.csv      # German headers, ';', Windows-1252
│   ├── products.xlsx       # Excel workbook with real date cells
│   ├── products.json       # JSON array of objects
│   └── no_header.txt       # pipe-separated, no header row
└── src/
    ├── main/java/importguard/
    │   ├── Main.java                    # thin entry point: wires ConsoleReportView + controller, exits
    │   ├── cli/                         # command line → immutable options
    │   │   ├── CliParser.java           # parses args (no printing, no file access)
    │   │   ├── CliOptions.java          # immutable record + Builder
    │   │   └── UsageException.java      # wrong number of arguments
    │   ├── controller/
    │   │   ├── ImportGuardController.java # read → detect → validate → report, returns the exit code
    │   │   └── ExitCode.java            # 0 / 1 / 2
    │   ├── view/                        # everything the user sees
    │   │   ├── ReportView.java          # view interface used by the controller
    │   │   ├── ConsoleReportView.java   # console text (stdout / stderr)
    │   │   ├── TextTable.java           # aligned console columns
    │   │   └── CsvReportWriter.java     # --report CSV (UTF-8 with BOM)
    │   ├── model/                       # domain types, no I/O
    │   │   ├── Table.java               # format-independent headers + rows (Table.Row)
    │   │   ├── Issue.java               # row / column / message / severity record
    │   │   ├── Role.java                # roles, EN/DE/RO header synonyms, units of measure
    │   │   ├── HeaderMode.java          # AUTO / YES / NO
    │   │   ├── ColumnMatch.java         # one detected role → column
    │   │   └── ColumnMapping.java       # all detected roles
    │   ├── io/                          # reading files into a Table
    │   │   ├── TableReader.java         # facade: load file, pick format, read
    │   │   ├── TableFormatFactory.java  # picks the format by extension or content
    │   │   ├── TableFormat.java         # strategy interface
    │   │   ├── DelimitedTextFormat.java # CSV / TXT / TSV strategy
    │   │   ├── XlsxFormat.java          # .xlsx strategy
    │   │   ├── JsonFormat.java          # JSON strategy
    │   │   ├── CsvParser.java           # quotes, delimiter detection
    │   │   ├── XlsxParser.java          # java.util.zip + DOM
    │   │   ├── JsonParser.java          # minimal JSON parser for arrays of objects
    │   │   ├── HeaderHeuristic.java     # does the first row look like a header?
    │   │   ├── TableBuilder.java        # raw records → Table (header handling, row numbers)
    │   │   ├── SourceFile.java          # bytes, extension, lazily decoded text
    │   │   ├── RawRecord.java           # parsed record with its line/row number
    │   │   └── ReadOptions.java         # delimiter + header mode
    │   ├── detection/
    │   │   ├── ColumnDetector.java      # header + content scoring, role assignment, --map
    │   │   └── ColumnStats.java         # per-column value statistics
    │   ├── config/
    │   │   ├── Config.java              # rules model
    │   │   ├── RulesFileParser.java     # rules file → Config
    │   │   ├── RulesFileWriter.java     # Config → rules file (--suggest-rules)
    │   │   └── DefaultRulesFactory.java # rules used by auto mode
    │   ├── validation/
    │   │   ├── Validator.java           # runs the rules, sorts issues
    │   │   ├── ValidationRule.java      # strategy interface
    │   │   ├── ColumnRule.java          # template method for single-column rules
    │   │   ├── ColumnsExistRule.java, RowWidthRule.java, RequiredRule.java, UniqueRule.java,
    │   │   │   NumberRule.java, DateRule.java, AllowedValuesRule.java, RecognisedValuesRule.java
    │   │   ├── RuleSetFactory.java      # Config → ordered list of rules
    │   │   └── RoleCoverageCheck.java   # auto mode: core roles not detected
    │   └── util/                        # final classes, private constructors, static methods
    │       ├── NumberParser.java        # decimal comma / thousands / currency parsing
    │       ├── Dates.java               # strict dates (uuuu, ResolverStyle.STRICT), pattern detection
    │       ├── TextDecoder.java         # encoding detection (BOM / UTF-8 / Windows-1252)
    │       ├── Text.java                # normalization, CSV escaping, column letters
    │       └── AppInfo.java             # name and version
    └── test/java/importguard/
        ├── MainTest.java                # CLI end to end, report, --suggest-rules, exit codes
        ├── cli/CliParserTest.java       # modes, option spellings, error messages
        ├── controller/ImportGuardControllerTest.java # flow against a recording view
        ├── view/ConsoleReportViewTest.java # rendering against captured streams, CSV report
        ├── io/TableFormatFactoryTest.java # format selection, .xls rejection
        ├── detection/DetectionTest.java # German/Romanian headers, Windows-1252, no header, xlsx, JSON, --map
        ├── validation/ValidatorTest.java # original 5-issue example, rules, number parsing
        ├── validation/ValidationRulesTest.java # each rule in isolation, rule order
        ├── util/TextTest.java           # helpers, utility-class shape
        └── testsupport/                 # TestData fixtures, XlsxTestWriter (also builds examples/products.xlsx)
```

---

## Architecture & design patterns

The code is split into layers. Dependencies point inwards: `cli`/`controller`/`view` use the logic packages, the logic packages use `model` and `util`, and nothing in the logic packages prints or knows about the command line.

| Layer | Package | Responsibility |
|---|---|---|
| Entry point | `importguard.Main` | Creates the console view and the controller, calls `System.exit` with the result |
| Control | `cli`, `controller` | Parse arguments into `CliOptions`; orchestrate read → detect → validate → report; map the outcome to an exit code |
| View | `view` | All output: console text, help/usage, errors, CSV report |
| Logic | `io`, `detection`, `config`, `validation` | Read files, detect columns, load/build rules, validate |
| Model | `model` | Immutable domain types (`Table`, `Issue`, `Role`, `ColumnMapping`, ...) |
| Utilities | `util` | Stateless helpers: `final` classes with private constructors |

Patterns used, and where:

- **Model–View–Controller.** `ImportGuardController` decides *what* happens and *what* to show; `ReportView` (implemented by `ConsoleReportView`) decides *how* it looks. The controller never prints, so it is tested with a recording view (`ImportGuardControllerTest`), and another front end (for example HTML or JSON output) only needs a new `ReportView`.
- **Strategy.** `io.TableFormat` has one implementation per format (`DelimitedTextFormat`, `XlsxFormat`, `JsonFormat`). `validation.ValidationRule` has one implementation per check (`RequiredRule`, `UniqueRule`, `NumberRule`, `DateRule`, `AllowedValuesRule`, `RecognisedValuesRule`, `ColumnsExistRule`, `RowWidthRule`); `Validator` runs whatever list it is given.
- **Factory.** `TableFormatFactory` picks the format strategy from the extension or the file content (and rejects old `.xls`). `RuleSetFactory` turns a `Config` into an ordered list of rules. `DefaultRulesFactory` builds the auto-mode `Config` from a detected `ColumnMapping`.
- **Facade.** `TableReader.read(path, options)` hides loading the bytes, decoding, choosing the format and building the `Table` behind one call.
- **Template Method.** `ColumnRule` resolves the column once per table and calls `checkValue` (or `checkRaw` for rules that need blanks) for each row; concrete rules only implement the check itself.
- **Builder + immutable value objects.** `CliOptions` is an immutable record built step by step by `CliParser` via `CliOptions.Builder`. `Table`, `Issue`, `ColumnMatch`, `ColumnMapping`, `ReadOptions` and `RawRecord` are records; collections are copied defensively.
- **Utility classes.** `NumberParser`, `Dates`, `TextDecoder`, `Text` and `AppInfo` are `final` with private constructors and only static members.

Adding a format means one new `TableFormat` plus one line in `TableFormatFactory`. Adding a rule means one new `ValidationRule` (usually a `ColumnRule`), a rules-file key in `RulesFileParser`/`RulesFileWriter` and one line in `RuleSetFactory`.

---

## Limitations

- **Excel:** only the first sheet of `.xlsx` is read. Old binary `.xls` is not supported. Formulas give their last saved value (what Excel stored), not a recalculated one.
- **Ambiguous numbers:** a single comma is always a decimal comma, so `1,200` means 1.2, not 1200. Use `1200` or `1.200,00` / `1,200.00` for thousands.
- **Detection is a heuristic:** check the printed mapping, especially for roles with lower confidence (for example 70%, from content only). When it is wrong, fix it with `--map`, or switch to a rules file with `--suggest-rules`.
- **Two numeric columns that both contain whole numbers** (for example a price list with whole-euro prices next to a quantity) may be told apart only by their headers. Without useful headers both look like quantities: the leftmost one becomes the quantity and the other the price, so use `--map` if that is wrong.
- **JSON:** only flat arrays of objects map cleanly. Nested values are kept as JSON text.
- **Rules files:** column names cannot contain `,` (lists are comma-separated) or `=`.
- The whole file is read into memory. That is fine for typical import files, but not for multi-gigabyte dumps.

---

## Roadmap

- Cross-column rules (e.g. `valid_to` after `valid_from`)
- Regex rules for codes
- Choosing the sheet of an `.xlsx` file
- HTML report

## Contributing

Ideas and pull requests are welcome. Open an issue describing the import problem you ran into.

## License

MIT

---

*Built by [Cristina Ghita](https://github.com/cristinamghita), a fixer at heart.* 🌿
