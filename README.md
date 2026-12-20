# ResolveIT | AI-Assisted IT Service Desk

A full-stack IT help desk where employees report issues, administrators assign them, technicians resolve them, and employees confirm closure. A small machine-learning service suggests a category for each new ticket, and staff review the suggestion.

Built as a local, educational MVP to demonstrate a complete three-tier application with role-based access control and a separate Python AI microservice.

> **Status:** local MVP for learning and portfolio use. It is not production-ready. See [Limitations](#limitations).

---

## Features

- **Authentication:** employee self-registration and login using JWT (1-hour expiry) with BCrypt password hashing.
- **Role-based access control**, enforced on the server, not just in the UI:
  - **Employee**: create tickets, view own tickets, confirm closure.
  - **Technician**: view only assigned tickets, review category, start and resolve work.
  - **Admin**: view all tickets, assign technicians, review category, publish knowledge-base articles.
- **Ticket lifecycle:** `OPEN → IN_PROGRESS → RESOLVED → CLOSED`, with illegal status jumps rejected by the API.
- **Activity history** recorded for creation, assignment, category review and every status change.
- **AI category suggestion** (Network, Hardware, Software, Access, Security) with a safe `OTHER` fallback when the AI service is offline or unsure.
- **SLA deadlines** by priority, with overdue tracking and an SLA performance metric.
- **Dashboard** with ticket counts, category breakdown and recent tickets, scoped to the signed-in role.
- **Search and status filters** on the ticket list.
- **Knowledge base** of support articles, readable by everyone and writable by admins.
- **Responsive UI** in plain CSS, usable on desktop and mobile.

## Tech stack

| Layer | Technology |
|---|---|
| Frontend | React 19, TypeScript, Vite, plain CSS |
| Backend | Java 17+, Spring Boot 3.5, Spring Security (JWT resource server), JDBC |
| Database | PostgreSQL |
| AI service | Python 3.11/3.12, FastAPI, scikit-learn (TF-IDF + Logistic Regression) |

## Architecture

```
Browser
   |
React + TypeScript  :5173      role-based UI
   |  REST + JWT
Spring Boot         :8080      security, business rules, JDBC, AI client
   |                  |
PostgreSQL :5432    FastAPI :8000
 (data)              (text classification)
```

The React app never talks to the database directly. The backend calls the AI service over HTTP; if that call fails or returns an invalid category, the ticket is saved as `OTHER` and the history records `FALLBACK`.

## Ticket lifecycle and SLA

```
Employee creates (OPEN) -> Admin assigns -> Technician starts (IN_PROGRESS)
   -> Technician resolves (RESOLVED) -> Employee confirms (CLOSED)
```

Assignment alone does not change status.

| Priority | Hours to deadline |
|---|---|
| LOW | 72 |
| MEDIUM | 48 |
| HIGH | 24 |
| CRITICAL | 4 |

SLA compliance = tickets resolved before their deadline ÷ resolved/closed tickets × 100. Deadlines are illustrative and do not use a business-hours calendar.

## AI classifier

- Pipeline: `TfidfVectorizer (1-2 grams) -> LogisticRegression`.
- Trained at startup on **40 synthetic examples** (8 for each of 5 categories). No dataset download or API key is needed.
- If the highest score is below **0.30**, the result is `OTHER`.
- The score is a model output, not a validated real-world probability.
- Staff can correct any suggestion from the ticket details screen.

## Project structure

```
ResolveIT/
├── database/setup.sql            # one-time role + database creation
├── backend/
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/resolveit/
│       │   ├── ResolveItApplication.java
│       │   ├── SecurityConfig.java      # JWT, BCrypt, CORS
│       │   ├── AuthController.java      # register, login, demo seeding
│       │   ├── AiClient.java            # AI HTTP client with fallback
│       │   └── TicketController.java    # tickets, workflow, articles
│       ├── main/resources/
│       │   ├── application.properties
│       │   └── schema.sql               # tables, constraints, indexes, seed articles
│       └── test/java/com/resolveit/SecurityConfigTest.java
├── frontend/
│   ├── package.json, tsconfig.json, index.html
│   └── src/ (main.tsx, api.ts, App.tsx, styles.css)
└── ai/
    ├── requirements.txt
    ├── main.py                          # model + FastAPI endpoints
    └── test_main.py
```

## Getting started (Windows, PowerShell)

### Prerequisites

Java 17 or 21 (JDK), Maven 3.9+, Node.js 22 LTS, **Python 3.11 or 3.12** (not 3.14, because the pinned scikit-learn version has no build for it), PostgreSQL 16/17 with pgAdmin, and Git.

### 1. Create the database

In pgAdmin, open a Query Tool on the `postgres` database and run these **one statement at a time**, replacing `CHANGE_ME_LOCAL` with your own password:

```sql
CREATE ROLE resolveit_app LOGIN PASSWORD 'CHANGE_ME_LOCAL';
```
```sql
CREATE DATABASE resolveit OWNER resolveit_app;
```

Tables are created automatically when the backend starts.

### 2. Start the AI service

```powershell
cd ai
py -3.12 -m venv .venv
.\.venv\Scripts\python.exe -m pip install --upgrade pip
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe -m uvicorn main:app --host 127.0.0.1 --port 8000
```

Check it at http://127.0.0.1:8000/docs.

### 3. Start the backend

In a new terminal (secrets are read from environment variables and never stored in files):

```powershell
cd backend
$env:DB_PASSWORD = Read-Host "Database password"
$env:DEMO_PASSWORD = Read-Host "New local demo password (12-72 bytes)"
$env:JWT_SECRET = [guid]::NewGuid().ToString("N") + [guid]::NewGuid().ToString("N")
mvn spring-boot:run
```

Wait for `Started ResolveItApplication`. Set the three variables again in any new terminal.

### 4. Start the frontend

```powershell
cd frontend
npm install
npm run dev -- --strictPort
```

Open **http://localhost:5173** (use `localhost` exactly, as CORS allows only that origin).

### Demo accounts

| Role | Email |
|---|---|
| Employee | `employee@resolveit.local` |
| Admin | `admin@resolveit.local` |
| Technician | `technician@resolveit.local` |

The password is the `DEMO_PASSWORD` you entered the **first** time the backend started successfully. Restarting does not change existing accounts. New registrations are always created as employees.

## Try the full workflow

1. **Employee:** New ticket, for example "Wi-Fi cannot connect" / "internet is slow", priority MEDIUM.
2. **Admin:** Tickets, open the ticket, choose a technician, Assign (status stays OPEN).
3. **Technician:** open the ticket, review category, Start work, then Mark resolved.
4. **Employee:** open the ticket, Confirm and close.

## API overview

| Method and path | Who | Purpose |
|---|---|---|
| `POST /api/auth/register` | Public | Create employee account |
| `POST /api/auth/login` | Public | Return JWT and user info |
| `GET /api/tickets` | Signed in | Role-scoped ticket list |
| `POST /api/tickets` | Employee | Create ticket (AI categorizes) |
| `GET /api/technicians` | Admin | List assignable technicians |
| `PATCH /api/tickets/{id}/assign` | Admin | Assign an active ticket |
| `PATCH /api/tickets/{id}/status` | Authorized | Legal status transition |
| `PATCH /api/tickets/{id}/category` | Staff with access | Correct the category |
| `GET /api/tickets/{id}/history` | Authorized | Ticket activity history |
| `GET /api/articles` | Signed in | Knowledge base |
| `POST /api/articles` | Admin | Create article |

AI service: `GET /health`, `POST /classify` with `{"text": "..."}`.

## Tests

```powershell
# backend folder
mvn test

# frontend folder
npm run build

# ai folder
.\.venv\Scripts\python.exe -m unittest -v
```

These are smoke and unit checks (password hashing, JWT secret length, classifier sample inputs, TypeScript build). They are not full integration or security tests.

<!-- After running the tests on your own machine, record the real results here. -->

## Screenshots

<!-- Add demo-data-only screenshots to docs/screenshots/ and link them here. -->

## Limitations

- Demo seed accounts, local only: no HTTPS, rate limiting, password reset, or production secrets management.
- The AI model is trained on a tiny synthetic dataset and has not been evaluated on real data.
- Priority is chosen by the employee; SLA hours are illustrative with no business-hours calendar.
- No concurrent-update protection, tamper-proof audit trail, attachments, email, or live notifications.
- The login token is kept in memory only, so refreshing the page requires signing in again.
- Do not expose this application to the internet as-is.

## Possible next steps

Automatic technician assignment, AI priority prediction, file attachments, email and real-time notifications, user administration, pagination, Docker and cloud deployment, and proper ML evaluation on permissioned, anonymized data.

## Security notes

Never commit database passwords, JWTs, `.env` files, or real employee data. Keep the `CHANGE_ME_LOCAL` placeholder in `database/setup.sql`.