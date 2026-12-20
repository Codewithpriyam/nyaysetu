# NyayaSetu (न्यायसेतु)

**A full-stack Java application for finding legal help, booking consultations and tracking cases in India.**

[Live website](https://www.nyayasetu.website) · [Backend host](https://nyayasetu-backend-sebt.onrender.com) · [GitHub repository](https://github.com/Codewithpriyam/nyaysetu) · [Run locally](#local-setup)

![Java 17](https://img.shields.io/badge/Java-17-ED8B00)
![Spring Boot 3.3.0](https://img.shields.io/badge/Spring_Boot-3.3.0-6DB33F?logo=springboot&logoColor=white)
![React 19](https://img.shields.io/badge/React-19-20232A?logo=react)
![MySQL](https://img.shields.io/badge/MySQL-4479A1?logo=mysql&logoColor=white)
![Flyway](https://img.shields.io/badge/Flyway-CC0200?logo=flyway&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-2496ED?logo=docker&logoColor=white)

People seeking legal help often have to connect information from a guide, a practitioner directory, a payment receipt and a meeting invitation themselves. NyayaSetu brings these steps into one account. A client chooses an advocate, reviews a server-calculated fee and follows the same booking ID through payment, scheduling and follow-up.

The central engineering problem is deciding **when a paid consultation exists**. A client can close the browser after checkout, a webhook can arrive first, or both paths can report the same payment. The backend reconciles these signals against a locked booking before creating the consultation.

> **Deployment status** — The Render deployment succeeded. Clerk uses a development instance, Razorpay runs in test mode and Kafka is disabled in the deployed environment. End-to-end verification of payments, email delivery and the hosted database is pending. Use sample data for evaluation.

## Contents

[Features and roles](#features-and-roles) · [Technology stack](#technology-stack) · [System architecture](#system-architecture) · [Booking and payments](#booking-and-payments) · [Transactional email](#transactional-email) · [Authentication and security](#authentication-and-security) · [Database](#database) · [API overview](#api-overview) · [Repository layout](#repository-layout) · [Local setup](#local-setup) · [Environment variables](#environment-variables) · [Cloud deployment](#cloud-deployment) · [Testing](#testing) · [Limitations and next steps](#limitations-and-next-steps) · [Developer](#developer)

## Features and roles

| Workspace | What the user can do |
| --- | --- |
| Client (`USER`) | Review a fee, submit a legal issue and supporting files, track appointments, download receipts, manage cases and leave feedback. |
| Advocate (`LAWYER`) | Review assigned requests, accept or decline, schedule or reschedule Google Meet appointments, maintain availability and fees, and record hearings for assigned cases. |
| Administrator (`ADMIN`) | Link accounts to advocate profiles, review bookings and email attempts, set commission, manage refunds, record settlements, resolve complaints and export payment data. |

**Legal guidance.** The application includes nine legal guide categories. The Groq integration supports chat, analysis of submitted document text, drafts, action plans and questions about a case owned by the caller. Conversations are stored per user. The service tries a list of model candidates. Treat generated answers as informational and review them with a qualified professional.

**Advocate directory.** The [backend datasets](backend/src/main/resources/officialStateAdvocates) contain **25,409 entries across 19 JSON files**. The frontend bundles a second copy for fallback searches. The [startup importer](backend/src/main/java/com/nyaysetu/backend/config/DataInitializer.java) seeds an empty advocate table and separately creates two featured booking profiles.

- The current search screen passes Jharkhand as the state. It filters by district and specialization and displays nine results per page.
- Search starts with the API. The [browser fallback](frontend/src/services/googlePlacesLawyerService.js) can use local JSON and, for an unfiltered search without local matches, OpenStreetMap Nominatim.
- The count describes bundled records. The [dataset generator](build_all_states_advocates_datasets.py) constructs names, enrolment identifiers, contact details and ratings. A directory entry is neither proof of professional registration nor an account enabled for checkout.

## Technology stack

| Layer | Implementation |
| --- | --- |
| Backend | Java 17, Spring Boot 3.3.0, Spring Web, Spring Security OAuth2 Resource Server, Spring Data JPA and Hibernate |
| Frontend | React 19.2.8, React Router 7.18.2, Vite 8.2.1, Axios 1.19.0, Tailwind CSS 3.4.19 and GSAP 3.15.0 |
| Data | MySQL, Flyway, H2 for backend tests |
| Integrations | Clerk React SDK 5.61.9, Razorpay Checkout, Resend HTTP API, Groq chat completions and optional Spring Kafka producer |
| Build and checks | Maven, Docker, npm, Oxlint, Spring Boot Test, JUnit and MockMvc |

Backend versions come from the [Maven project](backend/pom.xml). Frontend versions are resolved in the [npm lockfile](frontend/package-lock.json) from the [package manifest](frontend/package.json).

## System architecture

The repository builds a React single-page application and one Spring Boot API. The API owns the business transactions, scheduled workers and persistence layer.

```mermaid
flowchart LR
    DNS[GoDaddy DNS] -->|Website domain| Web[Vercel]
    Web -->|Serves React assets| UI[Browser]
    UI -->|Sign in| Clerk[Clerk]
    UI -->|HTTPS and bearer token| API[Spring Boot on Render]
    API -->|JWT signing keys| Clerk
    API -->|JPA and Flyway| DB[(Aiven MySQL)]
    UI -->|Test checkout| Pay[Razorpay]
    API -->|Orders and refunds| Pay
    Pay -->|Signed events| API
    API -->|Transactional mail| Mail[Resend]
    Mail -->|Signed delivery events| API
    API -->|Chat completions| AI[Groq]
    UI -->|Directory fallback| Map[OpenStreetMap Nominatim]
    API -.->|Optional payment snapshots| Kafka[Apache Kafka]
```

**Frontend.** [App.jsx](frontend/src/App.jsx) groups routes by access level. The [Axios client](frontend/src/services/api.js) requests a Clerk token and attaches it to API calls. [BookingWizard](frontend/src/components/payment/BookingWizard.jsx) collects client details, issue information and optional files before checkout. [BookingCenter](frontend/src/components/BookingCenter.jsx) provides role-specific actions and refreshes booking data.

**Backend.** Controllers expose REST endpoints under `/api/v1`. The [booking package](backend/src/main/java/com/nyaysetu/backend/booking) groups the booking service, payment gateway, document checks, transactional email queue and delivery webhook. Other controllers and services handle directory search, identity mapping, cases and AI conversations.

**Optional event streaming.** With `KAFKA_ENABLED=false`, Spring does not create the [payment publisher](backend/src/main/java/com/nyaysetu/backend/service/TransactionEventPublisher.java). Booking and payment history use MySQL directly. When enabled, the publisher scans payment revisions, waits for a broker acknowledgement and marks the matching revision published. Rapid updates can collapse into one snapshot. This repository contains no Kafka consumer.

## Booking and payments

```mermaid
sequenceDiagram
    participant C as Client browser
    participant B as Booking API
    participant D as MySQL
    participant R as Razorpay
    C->>B: Submit selected advocate and booking details
    B->>D: Save private draft with advocate ID and fee
    C->>B: Request checkout order
    B->>R: Create order when none exists
    B-->>C: Return order ID and amount
    C->>R: Complete test checkout
    R-->>C: Return payment ID and signature
    C->>B: Confirm checkout
    B->>R: Fetch payment after signature check
    R-->>B: Return payment details
    R-->>B: Independent signed capture webhook
    B->>D: Lock booking and record verified capture once
    B->>D: Save consultation, payment, history and mail events
```

The diagram shows one possible arrival order. Either verified capture path can finish the booking independently.

1. **Quote.** [BookingService](backend/src/main/java/com/nyaysetu/backend/booking/BookingService.java) checks profile availability, locks in the selected advocate and calculates the amount in paise from the stored rate and initial duration (20 minutes by default). Commission is recorded with the draft.
2. **Capture.** [BookingGateway](backend/src/main/java/com/nyaysetu/backend/booking/BookingGateway.java) requires test keys. The callback path verifies the checkout signature and fetches the payment. The webhook path verifies the raw body using `X-Razorpay-Signature`. Both check the order, captured status, INR currency and expected amount. A repeat of the same payment ID returns without creating a second consultation.
3. **Review.** Capture creates a `PENDING` consultation for the selected advocate. Acceptance requires no additional payment. The advocate supplies a Google Meet URL and a future time in IST. The service locks both participants and checks overlapping time intervals before scheduling.
4. **Completion.** The advocate can mark the session complete after its scheduled end. This moves the held payout to `PENDING_SETTLEMENT`. An administrator can record an external settlement. The settlement endpoint does not transfer money.
5. **Refunds.** Rejection or eligible cancellation requires a reason and opens refund review. An administrator requests the full refund using a stored idempotency key. The backend can poll an existing refund and process signed refund events. A processed refund updates the payment and queues a client notification.

## Transactional email

```mermaid
flowchart TD
    Change[Booking or payment change] --> Tx[Database transaction]
    Tx --> State[Business records]
    Tx --> Queue[Mail events with due times]
    Queue -->|After commit| Worker[Scheduled worker]
    Worker -->|Check recipient and meeting revision| Send[Resend API]
    Send -->|Temporary failure| Retry[Bounded retry with backoff]
    Retry --> Queue
    Send -->|Message ID| Log[Delivery log]
    Hook[Signed Resend webhook] -->|Match message ID| Log
```

The [worker](backend/src/main/java/com/nyaysetu/backend/booking/BookingMail.java) sends combined booking and payment confirmation to the client and a new request to the assigned advocate. Later events cover acceptance, rejection, scheduling, rescheduling, cancellation, refund and completion with a feedback request.

- Reminders are scheduled 24 hours and one hour before the appointment when those times are still in the future. A new meeting revision supersedes old reminders.
- Stable event identifiers and Resend idempotency keys protect retries. The admin log distinguishes API acceptance, delivery, delays and failures. A provider message ID alone does not establish inbox delivery.
- Test mode restricts delivery to the configured account address. Other recipients are blocked. Templates link to authenticated booking pages and omit legal attachments.

## Authentication and security

Clerk handles sign-in, registration and authentication emails. [Spring Security](backend/src/main/java/com/nyaysetu/backend/config/SecurityConfig.java) uses stateless bearer authentication with a configured issuer and JWKS URL. Provider webhooks have their own signature checks.

- The [JWT converter](backend/src/main/java/com/nyaysetu/backend/config/ClerkJwtAuthenticationConverter.java) reads the subject and trusts the email claim only when `email_verified` is boolean `true`. [UserService](backend/src/main/java/com/nyaysetu/backend/service/UserService.java) maps the subject to a local user, checks configured privileged emails and respects explicit profile links.
- The server enforces administrator and advocate route permissions. Booking queries are scoped by role. Case reads and document access check the owner, assigned advocate or administrator.
- Booking uploads accept up to five files, 5 MB each, within a 26 MB request limit. [DocumentCheck](backend/src/main/java/com/nyaysetu/backend/booking/DocumentCheck.java) checks extensions and content for PDF, JPEG, PNG, DOC and DOCX. Content checks do not establish that a document is malware-free.

## Database

[Flyway migrations](backend/src/main/resources/db/migration) describe the schema history. The runtime configuration also enables Flyway baselining and Hibernate `ddl-auto=update`. Review both before applying the release to an existing database.

| Versions | Main changes |
| --- | --- |
| V1–V2 | Users, directory records, lawyer profiles, consultations, history, notifications, audit records and payments |
| V3–V4 | Cases, hearings, document metadata and AI conversations |
| V5–V7 | Gateway references, settlement fields, manual profile mapping and payment publication revisions |
| V8–V9 | Booking checkouts, file metadata and content, commission policy, consultation references and Razorpay payment default |
| V10 | Scheduled mail events, provider IDs, delivery state, meeting revisions and feedback |

`booking_checkouts` associates a client and lawyer profile with the quote and gateway references. A successful capture links it to a consultation. Payments reference consultations. Booking attachments use database-backed content, while case files use the backend's local `uploads/` directory with metadata in MySQL.

## API overview

Paths below are relative to `/api/v1`. The API expects `Authorization: Bearer <clerk-session-token>` for application requests. The two webhook handlers authenticate provider signatures instead.

| Area | Representative endpoints |
| --- | --- |
| Identity | `GET /me`, `POST /me/sync` |
| Guides | `GET /categories`, `GET /legal-guides/{slug}` |
| Directory | `GET /lawyers/categories`, `GET /lawyers/search?state=Jharkhand&district=Ranchi&page=1`, `GET /lawyers/profiles/{slug}` |
| AI | `POST /ai/chat`, `POST /ai/analyze-document`, `POST /ai/generate-draft`, `POST /ai/roadmap`, `POST /ai/case-context`, `GET /ai/history` |
| Cases | `POST /cases`, `GET /me/cases`, `GET /cases/{id}`, `POST /cases/{id}/documents`, `POST /lawyer/cases/{id}/hearings` |
| Checkout | `POST /bookings`, `GET /bookings`, `POST /bookings/{id}/order`, `POST /bookings/{id}/confirm` |
| Advocate | `GET /lawyer/profile`, `POST /lawyer/bookings/{id}/accept`, `POST /lawyer/bookings/{id}/schedule`, `POST /lawyer/bookings/{id}/reschedule` |
| Records | `GET /me/payments`, `GET /bookings/{id}/receipt`, `GET /bookings/{id}/files/{file}` |
| Administration | `GET /admin/payments`, `POST /admin/bookings/{id}/refund`, `GET /admin/bookings/{id}/emails`, `PUT /admin/bookings/commission` |
| Webhooks | `POST /payments/razorpay/webhook`, `POST /email/resend/webhook` |

Use `POST /bookings` with a JSON `details` part and optional `files` in a multipart request. The former `POST /consultations` endpoint returns HTTP 410. For paginated search, supply a one-based `page` to receive `advocates`, `total` and `totalPages`. Add `category` to filter by specialization.

## Repository layout

```text
backend/
  Dockerfile
  pom.xml
  src/main/java/com/nyaysetu/backend/
    booking/                         Checkout, scheduling and email
    config/                          Security, CORS and seed data
    controller/                      REST handlers
    dto/  model/  repository/        API contracts and persistence
    service/                         Identity, AI, files and payment publishing
  src/main/resources/
    db/migration/                    Flyway SQL
    officialStateAdvocates/          Directory seed files
  src/test/                          Backend tests and H2 configuration
frontend/
  public/                            Static assets
  src/
    App.jsx                          Routes and access checks
    components/  pages/  sections/   Shared UI and role-specific screens
    services/  data/                 API clients and fallback data
  package.json
  package-lock.json
  vercel.json                        SPA routing
```

## Local setup

Use JDK 17, Maven 3.9.x, MySQL 8, npm and a Node.js version supported by the locked Vite release (`^20.19.0` or `>=22.12.0`). You need a Clerk development instance for authenticated screens. Run the following commands from a fresh clone.

```bash
git clone https://github.com/Codewithpriyam/nyaysetu.git
cd nyaysetu
cp -n backend/.env.example backend/.env
cp -n frontend/.env.example frontend/.env
```

On Windows, run these commands in Git Bash or copy both examples manually without replacing existing files. Create an empty MySQL database named `nyayasetu` and grant your application user permission to create and update its schema. Fill in the database and Clerk values below before starting the API.

**Terminal 1 — API**

```bash
cd backend
mvn spring-boot:run
```

**Terminal 2 — frontend**, starting at the repository root

```bash
cd frontend
npm ci
npm run dev
```

Visit `http://localhost:5173` or the URL printed by Vite. Sign in and check that `GET /api/v1/me` returns your expected role. The backend uses port 8080 by default. If Vite selects another port, include that origin in the backend CORS configuration.

## Environment variables

Use [backend/.env.example](backend/.env.example) and [frontend/.env.example](frontend/.env.example) as templates. Values below are examples. Keep real credentials in ignored local files or the hosting platform's secret store.

**Frontend** — only public, browser-visible settings belong in `VITE_` variables.

```dotenv
VITE_CLERK_PUBLISHABLE_KEY=<clerk-publishable-key>
VITE_API_BASE_URL=http://localhost:8080/api/v1
```

**Backend** — minimum local database and identity settings

```dotenv
DB_HOST=localhost
DB_PORT=3306
DB_NAME=nyayasetu
DB_USER=<application-user>
DB_PASSWORD=<database-password>
DB_SSL=false
CLERK_ISSUER=<clerk-issuer-url>
CLERK_JWKS_URL=<clerk-jwks-url>
CORS_ALLOWED_ORIGINS=http://localhost:5173
```

Configure Clerk to supply the primary `email` and its actual boolean `email_verified` status in the signed session token. The frontend key, issuer and JWKS URL must belong to the same instance. Booking requires an email matching the authenticated account.

| Backend settings | Purpose |
| --- | --- |
| `ADMIN_EMAIL`, `LAWYER_MAPPINGS` | Optional role bootstrap. Use comma-separated mappings such as `first@example.invalid=shruti,second@example.invalid=prince-kumar`. |
| `GROQ_API_KEY` | Enables calls to Groq from the server. Use non-sensitive sample prompts. |
| `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET` | Configure a test key pair and a separate webhook signing secret. All three are required by the booking gateway. |
| `PLATFORM_COMMISSION_RATE` | Initial commission fraction, default `0.10`. A saved booking policy overrides it for new drafts. |
| `RESEND_API_KEY`, `MAIL_FROM`, `RESEND_TEST_MODE`, `RESEND_TEST_RECIPIENT` | Start with `true` for test mode and the Resend account email as the only recipient. |
| `NYAYSETU_SITE_URL`, `RESEND_WEBHOOK_SECRET` | HTTPS website origin for links and a separate delivery signing secret. Live sending requires a verified `notifications@<domain>` address and test mode disabled. |
| `KAFKA_ENABLED`, `SPRING_KAFKA_BOOTSTRAP_SERVERS`, `PAYMENT_TOPIC` | Leave disabled for local use without a broker. The default topic is `nyaysetu.payment.v1`. |

## Cloud deployment

| Component | Deployment and configuration |
| --- | --- |
| Website and DNS | GoDaddy manages the domain and DNS. Vercel serves the frontend. The [rewrite](frontend/vercel.json) routes deep links to `index.html`. |
| API | Render runs the [backend Dockerfile](backend/Dockerfile) with `backend/` as the build context. Maven packages the JAR and a non-root Java 17 runtime starts it. `PORT` takes precedence over `SERVER_PORT`. |
| Persistence | Aiven hosts MySQL. Supply its host, port, schema and credentials to Render and set `DB_SSL=true` for the hosted connection. Flyway runs on application startup. |
| Identity and integrations | Clerk handles identity. The backend calls Razorpay, Resend and Groq. Apache Kafka is optional and disabled on this deployment. |
| Version control | GitHub hosts the source. A push to `master` may trigger deployment. |

Set Vercel's `VITE_API_BASE_URL` to `https://nyayasetu-backend-sebt.onrender.com/api/v1`. Configure the API to allow the website origin `https://www.nyayasetu.website`. The frontend rewrite does not forward webhooks. Register them on the backend host, preserving the request body and provider headers.

| Provider | Backend path | Events handled |
| --- | --- | --- |
| Razorpay test mode | `/api/v1/payments/razorpay/webhook` | `payment.captured`, `refund.processed`, `refund.failed` |
| Resend | `/api/v1/email/resend/webhook` | `email.delivered`, `email.delivery_delayed`, `email.bounced`, `email.failed`, `email.complained`, `email.suppressed` |

## Testing

Run from the repository root after installing frontend dependencies.

```bash
mvn -f backend/pom.xml clean test
npm --prefix frontend run lint
npm --prefix frontend run build
```

The [backend suite](backend/src/test/java/com/nyaysetu/backend) covers access checks, directory seeding and pagination, payment replay, scheduling conflicts, refund authorization, email retries and webhook signatures. Tests use H2 with Flyway disabled and mock external calls. [ReleaseConfigTests](backend/src/test/java/com/nyaysetu/backend/config/ReleaseConfigTests.java) checks migration resources. Executing the SQL against MySQL is a separate verification step. The Docker build skips tests, and the frontend provides lint and build scripts without a dedicated test runner.

### End-to-end verification checklist

- [ ] Start against a disposable MySQL schema, inspect Flyway history and verify the seed count. Restart and check that the import does not duplicate rows.
- [ ] Sign in with separate client, advocate and admin accounts. Verify that a second advocate cannot access the first advocate's booking or files.
- [ ] Complete a Razorpay test checkout. Verify that callback and webhook delivery produce one consultation and one payment. Exercise rejection and confirm the refund status.
- [ ] Schedule and reschedule a meeting. Check the IST time, reminder revisions, Resend delivery events and authenticated document access.

## Limitations and next steps

| Current limitation | Proposed improvement |
| --- | --- |
| Directory records include generated data. Online booking is limited to featured profiles. | Validate source provenance and professional registrations before expanding directory coverage. |
| Case files depend on the API's local filesystem. | Provision durable private storage and test recovery across redeployments. |
| Hibernate schema updates run alongside Flyway. | Validate a fresh MySQL installation in CI and move schema changes under migration control. |
| Frontend lint and build checks do not exercise a complete user journey. | Add browser tests for role boundaries, checkout interruptions and meeting changes. |

## Developer

**Priyam Kumar** · [GitHub](https://github.com/Codewithpriyam) · [LinkedIn](https://www.linkedin.com/in/priyam-kumar-5057a123b/) · [Portfolio](https://www.priyam.site)

**License** — Proprietary. All rights reserved.
