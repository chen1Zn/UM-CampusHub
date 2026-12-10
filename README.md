# UM Campus Service Platform

WIX1002 FOP Hackathon · Track 2 Campus Life & Student Services · SDG 11 (and SDG 4)

One Java application with four campus services:

| Module | What it does |
|---|---|
| CampusFind | Lost and found: post lost/found items, search, claim found items, admin approves claims |
| StudySpace | Study room booking with fixed 2-hour slots, daily limit, waitlist and automatic promotion |
| CampusFix | Hostel repair tickets: submit, admin moves status forward, student rates the fix |
| CampusDesk | Campus places, walking routes, step-by-step errand checklists, and an AI assistant (ILMU API) |

Backend: Java only (plain arrays with counters, no Java Collections). All logic, rules, file I/O and exceptions are in Java.

Frontend (main GUI): a web page (HTML/CSS/JavaScript in `web/`) opened in the browser. It talks to the Java backend
through a small local web server written in Java with the JDK's built-in `com.sun.net.httpserver` (package `campus.web`,
no extra library). The web page only shows data and sends forms; every action calls a Java service.
The program also keeps the Scanner text menu (required by the hackathon) and the older Swing window.
All three call the same Java backend (`CampusSystem`).

How the frontend connects to the backend:

```
Browser (web/app.js)  --HTTP: GET/POST /api/<module>/<action>-->  campus.web.WebServer (Java, localhost only)
                      <--JSON built with String methods----------   -> FindApi / StudyApi / FixApi / DeskApi (extend ApiModule)
                                                                    -> CampusFindService, StudySpaceService, ... (same as text menu)
                                                                    -> data/*.txt
```

## Requirements

- JDK 17 or newer
- Apache NetBeans (any recent version) or any Java IDE
- Internet access for the AI assistant only; every other feature works offline

## Set up the AI key

1. Copy `config.example.txt` to `config.txt` in the project folder (the same folder as `pom.xml`).
2. Put your ILMU API key after `api_key=`. Keys are created at https://console.ilmu.ai (Dashboard).
3. `config.txt` is listed in `.gitignore`; never commit it or include it in the submission zip.

Without `config.txt`, or without internet, the AI assistant shows a clear fallback message and the rest of the program keeps working.

## Run in IntelliJ IDEA

1. File → Open → choose this folder (the one with `pom.xml`) → Open as Project. IntelliJ imports it as a Maven project.
2. Make sure a JDK 17+ is selected (File → Project Structure → Project → SDK).
3. Open `src/main/java/campus/web/WebMain.java` and click the green Run arrow next to `main`.
   The browser opens http://localhost:8080/ by itself (if not, open that address). Type `q` in the Run window to stop.
4. Check that the run configuration's Working directory is the project folder (Run → Edit Configurations), so the program finds `web/`, `data/` and `config.txt`.
5. `src/main/java/campus/Main.java` asks for the mode: `1` web interface, `2` text menu (Scanner), `3` classic Swing window.
   `GuiMain.java` opens the Swing window directly.

## Run in NetBeans

1. File → Open Project → choose this folder (NetBeans recognises it from `pom.xml`).
2. Click Run (main class `campus.Main`).
3. In the Output window, type `1` for the web interface (browser), `2` for the text menu or `3` for the Swing window.

The program reads and writes the `data/` folder in the project folder, so run it from the project folder.

## Run from a terminal (no IDE)

Windows (PowerShell), in the project folder:

```powershell
javac -encoding UTF-8 -d out (Get-ChildItem -Recurse -Filter *.java src).FullName
java -cp out campus.Main
```

macOS / Linux:

```bash
javac -encoding UTF-8 -d out $(find src -name "*.java")
java -cp out campus.Main
```

## Demo accounts

| Role | ID | Password |
|---|---|---|
| Student | 25000001 | pass123 |
| Student | 25000002 | pass123 |
| Student | 25000003 | pass123 |
| Admin | A001 | admin123 |

New students can register from the login screen or the text menu.

## Data files (all in `data/`)

Fields are separated by `|`. Every change is saved immediately and reloaded on the next start.

| File | Line format |
|---|---|
| users.txt | `ROLE\|id\|name\|password\|hostel-or-office` |
| lostitems.txt | `id\|ownerId\|createdDate\|kind\|itemName\|description\|location\|eventDate\|status\|claimantId\|claimProof` |
| rooms.txt | `roomId\|name\|location\|capacity\|status` |
| bookings.txt | `id\|ownerId\|createdDate\|roomId\|date\|slot\|status` |
| repairs.txt | `id\|ownerId\|createdDate\|hostel\|roomNo\|category\|description\|status\|rating\|adminNote` |
| places.txt | `placeId\|name\|description\|openingHours\|note\|mapX\|mapY` (-1 = not on the map) |
| routes.txt | `fromPlaceId\|toPlaceId\|directions\|minutes\|x,y;x,y;...` (road points on the map, `-` if none) |
| campus_map.png | campus map image, from OpenStreetMap (© OpenStreetMap contributors) |
| guides.txt | `guideId\|title\|placeId\|step1;step2;...` |
| errands.txt | `id\|ownerId\|createdDate\|guideId\|progress` |
| ai_log.txt | every AI question and reply shown to a user |

Admin reports are written to `reports/report_<module>_<date>.txt`.

## Project structure

```
src/main/java/campus/
  Main.java, CampusSystem.java      entry point and backend facade
  model/        User → Student, Admin;  CampusRecord → LostItem, Booking, RepairTicket, Errand;
                StudyRoom, Place, Route, ErrandGuide
  exception/    CampusException and 8 custom exceptions
  service/      AuthService, CampusFindService, StudySpaceService, CampusFixService, CampusDeskService
  util/         FileManager, Validator, AIHelper
  ui/console/   Scanner text menu (ConsoleMenu + one console class per module)
  ui/gui/       Swing GUI (LoginWindow, MainWindow + one panel per module, CampusMapPanel)
  web/          WebMain, WebServer, Request, Json, SessionStore, ApiException,
                ApiModule → FindApi, StudyApi, FixApi, DeskApi
web/            index.html, app.css, app.js (the web page), lib/leaflet (map library, BSD-2 licence)
data/           all saved data (.txt) and the campus map image
reports/        admin reports and the test log (test_log_<date>.txt)
agentic/        AI-assisted review workflow: prompts, tickets T01-T08, writer and reviewer reports,
                WORKFLOW_REPORT.md (summary for the project report)
AGENTS.md       rules given to the AI coding agents (course rules, never open config.txt)
```

## Testing

`reports/test_log_2026-12-09.txt` records the last full check: compile with `--release 17`, 65 web API checks
(login, register, every module action, permissions, logout) and text-menu checks. All passed.

Map data © OpenStreetMap contributors (ODbL). The interactive map uses Leaflet 1.9.4 (BSD-2-Clause), stored in `web/lib/leaflet`
so the page works without internet.

The full design (class signatures, business rules, exceptions, file formats) is in `spec.md`.
