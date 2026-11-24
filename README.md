# Atlan Suites

![Atlan Suites logo](readme-assets/atlan-suites-logo.jpeg)

Hotel management application built with Angular and Spring Boot. It supports public accommodation and service catalogs, reservations with optional services, Wompi payments, reservation refund records, client reservation history, staff management, an operator front desk board, a janitor and laborer room portal, administrator reporting and AtlanPlus+ subscriptions with an accelerated application clock.

## Technology stack

| Area | Technologies and purpose |
| --- | --- |
| Frontend | Angular 19 standalone components, Angular Router, TypeScript 5.7 and SCSS. Client-side rendering, with SSR disabled. |
| Reactive state | RxJS 7.8 for HTTP composition, route-driven reads and local component events. |
| Translations | Transloco 8.4 with JSON dictionaries per language; Angular locale data formats dates, numbers and currency. |
| Charts | Apache ECharts 6.1.0, imported directly without an Angular wrapper. |
| Maps | MapLibre GL JS 6.19 with OpenFreeMap vector tiles (no API key), downloaded only when the landing map section approaches the viewport. |
| Booking assistant | Gemini API free tier (`gemini-3.5-flash-lite`, `generateContent` with function calling), called only from Spring through `RestClient`. |
| Backend | Spring Boot 4.1.0, Java 17+, Spring MVC and constructor-based dependency injection. |
| Persistence | Spring Data JPA, Hibernate and H2. Lombok generates entity accessors. |
| Validation | Bean Validation and service-level business rules, with structured API errors. |
| API documentation | Springdoc OpenAPI 3.1.1 generates the API specification and Swagger UI. |
| Build tools | Project-local Angular CLI and npm, Maven Wrapper and Make. |

## Project structure

```text
Angular-Frontend/
  src/app/
    pages/                          Routed pages and their local components
    components/                     Components shared across pages
    services/                       HTTP communication
    models/                         TypeScript interfaces and enums
      dto/request/                  API request interfaces
      dto/response/                 API response interfaces
    utils/                          Shared form and navigation helpers
    app.routes.ts                   Route definitions and lazy loading
  public/                           Static runtime assets
    i18n/                           Translation dictionaries for all eight languages
    icons/                          Dashboard metric icons
    images/                         Application images
  scripts/check-i18n.mjs            Translation checker run by make i18n
Springboot-Backend/
  src/main/java/com/example/demo/
    controller/                     REST endpoints
    service/                        Application logic and transactions
    repository/                     Spring Data JPA queries
    entities/                       Persistent domain model
    dto/                            API contracts
      request/                      Operation-specific request models and entity conversion
      response/                     Read models and reporting aggregates
    exception/                      Structured API error handling
  src/main/resources/
    application.properties          Server, persistence and API configuration
  src/test/java/com/example/demo/
    DemoApplicationTests.java       Application-wide startup verification
    controller/
      Integration/                  Controller integration tests
      Mock/                         Controller unit tests with Mockito
    repository/
      Integration/                  ClientRepositoryTest and future repository integration tests
      Mock/                         Repository unit tests with Mockito
    service/
      Integration/                  ReservationServiceTest, BookingServiceTest and GuestCountryServiceTest with real JPA/H2
      Mock/                         ReservationServiceTestMock and BookingServiceTestMock with Mockito
readme-assets/                      README images and PlantUML diagram source
```

### Postman collection

Import [`postman/Atlan-Suites.postman_collection.json`](postman/Atlan-Suites.postman_collection.json) into Postman. The collection groups the REST controller endpoints by feature. In its **Variables** tab, set `baseUrl`, `email`, `password` and the identifiers and dates needed for your test data. The login request stores the returned JWT and profile identifiers in collection variables. Protected requests inherit the bearer token, while public requests do not send it. The JWT lasts 20 seconds: run **Autenticación → Renovar JWT** before expiry or sign in again. Renewal and logout revoke the previous token. Google requests require a valid Google credential. The card examples are simulated, and write requests affect the configured backend database. Avoid sharing a collection export containing your credentials or tokens.

## Architecture and API contracts

Angular owns rendering and navigation. Its services use `HttpClient` to exchange JSON with Spring Boot. Backend controllers delegate application operations to services, which use repositories for persistence. Transaction boundaries belong to the service layer.

```mermaid
flowchart LR
    subgraph Angular[Angular frontend]
        Pages[Pages and components] --> Http[Services / HttpClient]
    end
    subgraph Spring[Spring Boot backend]
        Controllers[REST controllers] --> Logic[Services]
        Logic --> Repositories[Repositories / JPA]
    end
    Http <-->|HTTP / JSON| Controllers
    Repositories <--> Database[(H2)]
```

Request DTOs describe the data accepted by each operation and convert it to entities for the service layer. Response DTOs and repository projections select the fields needed by each screen instead of returning complete persistence graphs. Passwords and card details are accepted only when needed and are not returned. Angular request and response interfaces follow the corresponding API contracts. Entity relationships also use `@JsonIgnore` as a safeguard against nested entity serialization. API responses still use DTOs and projections, which explicitly choose the fields returned. Traditional login uses `POST /auth/login` with the email and password in a JSON body. Spring Security checks BCrypt credentials and the response contains a signed JWT valid for 20 seconds, roles and profile identifiers. The JWT carries the account ID and expiry, without roles. Angular stores it in localStorage and retrieves the authenticated profile from `GET /auth/me`. On the home route, Angular calls that endpoint for an existing session and redirects to the appropriate role area. Without a valid session or when the API cannot be reached, the public landing remains available. `/hotel` shows the same landing without that redirect, so any role can visit it while signed in. Angular renews the JWT ten seconds before expiry using `POST /auth/renew`. The backend revokes the previous token by storing its SHA-256 hash and expiry in `revoked_jwt`. `POST /auth/logout` revokes the current token before local logout. Expired revocations are cleaned at midnight UTC using real time. Every backend restart invalidates earlier JWTs using a per-instance marker. This setup assumes a single backend instance. If renewal cannot complete before expiry, the user must sign in again. A stateless security filter validates bearer tokens and loads current roles from the database. Missing or invalid credentials produce 401 and insufficient permissions produce 403. An Angular interceptor attaches it to backend requests, and route guards guide navigation according to the stored roles. Backend access checks compare the authenticated account with the requested client, worker, operator or reservation. Passwords are stored with Spring Security BCrypt. Java dates use ISO strings in Angular, with date-only values kept as `YYYY-MM-DD`. TypeScript models use explicit enum values matching Java and optional properties for absent data. Strict null checking, `noUncheckedIndexedAccess`, `exactOptionalPropertyTypes` and Angular strict template checking are enabled.

API resources use paths such as `/clients`, `/rooms` and `/reservations`, without an `/api` prefix. CORS allows `http://localhost:4200`, `https://atlansuites.com`, and the project’s Firebase Hosting origins. API errors carry `status`, `error`, `message`, `path` and optional `fieldErrors`; shared frontend helpers map field errors and page-loading failures into the interface.

Angular keeps the session and profile identifiers locally and uses route guards for navigation. These identifiers and guards do not constitute an authorization boundary. The backend validates the token, roles and ownership for the protected operations. Online payments use Wompi. Reception can also record cash payments.

## Angular composition and reactive state

`AppComponent` contains `RouterOutlet`. Routed pages coordinate data loading and navigation, shared components live under `components/`, and components used by only one page live under that page. Templates and SCSS remain in external files. Public pages compose the shared header and footer where their implemented design uses them. Staff pages use the administration header.

The administrator and front desk areas use a sidebar for navigation. It starts open at viewport widths of 64rem and above, and **Menu** toggles it. On narrower screens, **Menu** opens the sidebar as a dialog. The navigation list can scroll while **My profile**, **Sign out** and **Go to hotel** stay visible at the bottom. **Go to hotel** opens the public landing page while keeping the staff session active.

```mermaid
flowchart TD
    App[AppComponent] --> Outlet[RouterOutlet]
    Outlet --> Pages[Routed pages]
    Pages --> Shared[Shared components]
    Pages --> Local[Page-specific components]
    Pages --> Services[Angular HTTP services]
    Services --> API[Spring Boot REST API]
```

Inputs use `@Input`. Component outputs expose read-only Observables backed by local Subjects through `@Output` aliases. State uses RxJS rather than signals or `EventEmitter`.

| Mechanism | Technical decision |
| --- | --- |
| `switchMap` | Replace stale route-dependent reads and cancel superseded HTTP requests. |
| `forkJoin` | Combine independent finite HTTP requests. |
| `concatMap` / `exhaustMap` | Preserve operation order or ignore repeated submissions while an operation is running. |
| `BehaviorSubject` / `combineLatest` | Combine local selections and loaded data without a global event bus. |
| `AsyncPipe` / `takeUntilDestroyed` | Release subscriptions with their owning component. |
| Inner `catchError` | Recover individual requests without terminating a reusable action stream. |

Booking navigation uses an explicit `step` query parameter. The guest chooses dates, a room type, a floor and room, optional services, and a payment option. The draft persists across steps, and date changes invalidate dependent selections. Reservation card details are entered at Wompi Checkout. AtlanPlus+ collects card details in the official Wompi tokenization widget. Static files under `public/` are served from the frontend root, for example `/icons/wallet.png`.

## Translations

The interface is available in English, Spanish, French, Portuguese, Simplified Chinese, Russian, Arabic and Hebrew. **Language** at the end of the public header menu lists the available languages and marks the current one. In the administrator and front desk sidebars, select the current language to show the other choices. The interface reads the browser choice from `localStorage` (`atlan-language`) and reloads after a change. For a signed-in account, the server must first save the new preference. Signing in applies the account preference to the browser. New accounts start in English, and demo accounts use English, Spanish, French or Simplified Chinese. The access token is also stored in `localStorage` after traditional or Google login.

`app.config.ts` reads the saved language before Angular starts. It configures Transloco, sets `LOCALE_ID` (for example `en-US`, `es-CO` or `ar`) and, before the first render, loads the dictionary and that language's Angular locale data, so the date, number and currency pipes follow the language. Locale data is downloaded only for the chosen language, keeping it out of the initial bundle. Arabic and Hebrew also set `dir="rtl"` on the page, and flex and grid layouts mirror automatically. English is the fallback: a key missing from another dictionary shows its English text. PDFs and transactional emails resolve the recipient or signed-in account’s preferred language from `users.preferred_language` and use the server dictionaries in `Springboot-Backend/src/main/resources/i18n/`. The accounting PDF contains the current chart captures, so chart labels reflect the interface displayed when it was downloaded.

| Piece | Location |
| --- | --- |
| Available languages and the saved choice | `src/app/utils/language.ts` |
| Dictionaries, one per language with the same keys | `public/i18n/<code>.json` |
| HTTP loader for the dictionaries | `src/app/transloco-loader.ts` |
| Checker for keys and hardcoded template text | `scripts/check-i18n.mjs` (`make -C Angular-Frontend i18n`) |

Every visible text goes through a key. Templates use the `transloco` pipe:

```html
<h1>{{ 'rooms.list.title' | transloco }}</h1>
<app-skeleton [label]="'rooms.list.loading' | transloco" />
<button [attr.aria-label]="'common.closeNotification' | transloco">✕</button>
<p>{{ 'rooms.roomNumber' | transloco: { number: room.number } }}</p>
<span>{{ 'enums.roomStatus.' + room.status | transloco }}</span>
<p>{{ (saving ? 'common.saving' : 'rooms.form.save') | transloco }}</p>
```

TypeScript uses `translate('key', params)` from `@jsverse/transloco` inside methods, getters, callbacks or component fields, never in module-level constants, which run before the dictionary loads. Constants and models store keys instead, and properties that hold keys end in `Key` (`labelKey`, `titleKey`). Form messages in `form-messages.ts` are keys that `FormFieldComponent` translates; its `messageParams` input fills placeholders such as `{{ years }}`.

Plurals use two keys (`nightsOne`, `nightsMany`). Each enum value needs an `enums.<enumName>.<VALUE>` key. Data from the database (names, descriptions, categories) and messages written by the backend are shown as received, in English.

To add a language, copy `en.json` to `public/i18n/<code>.json`, translate its values, add the language to `LANGUAGES` in `language.ts` (with its locale and writing direction), and add a loader for its Angular locale data to `LOCALE_DATA` in `app.config.ts`. ECharts writes its own accessible chart descriptions; if ECharts ships that language, declare `echarts/i18n/lang<CODE>-obj.js` in `echarts-locales.d.ts`, register it in `analytics-chart.component.ts` and list it in `allowedCommonJsDependencies` in `angular.json`. Languages ECharts does not ship (Hebrew) fall back to its English texts. `make -C Angular-Frontend i18n` reports dictionaries with missing or extra keys, keys used in code that do not exist, enum values without translation and visible text written directly in templates.

## Reservation consistency and billing

| Collaborator | Responsibility |
| --- | --- |
| `BookingService` | Availability, quotes and creation with physical room allocation. |
| `ReservationServiceImpl` | Existing reservation reads, edits, cancellation, deletion and client history. |
| `ReservationRules` | Shared date, capacity and service-selection rules. |
| `ReservationBillingService` | Folios, historical prices, verified payments, cash and refunds. |
| `BookingPaymentValidator` | Payment amount validation. |
| `WompiPaymentService` | Signed checkout, event verification, scheduled renewals and refunds for approved payments that cannot be applied. |

Creation locks the selected room type inside the transaction and rechecks overlapping non-cancelled reservations. A submitted `room.roomId` requests that exact unit. If it becomes unavailable, Angular refreshes the floor plan so the guest can choose another. The **Assign me a room** action sends `room.automaticAssignment: true`. The server chooses uniformly from all available rooms of the selected type. Legacy requests that only specify the type still receive the first available room. Availability uses strict overlap boundaries, allowing one stay to begin on another's checkout date. `GET /reservations/available-room-types` returns counts and `GET /reservations/floor-rooms` returns the plan data for the selected dates and guests.

The fixed inventory has 56 rooms on floors 40–50. Floors 47–49 have two Suites and two Executive rooms each. On an existing database, startup adds the six new Executive rooms by room number and keeps the existing room and reservation records. The booking floor carousel centers the selected floor, shows its availability for the chosen room type, and updates the square plan below it. Guests can drag the carousel with a mouse, swipe on a touchscreen, select a floor card or use the keyboard. Cards scroll into view during a drag. Releasing centers the nearest floor and opens its plan. The carousel stops at floors 40 and 50. The list beside the plan shows room numbers and types, with the chosen type first. Guests can select a room from either view. Rooms open onto the circulation space around an elevator lobby. Rooms of the same type have identical dimensions in the plan. Doors and windows show how each room connects to the floor, and beds, bathrooms and TVs follow the type's specifications. Inactive rooms, rooms booked for the selected dates and rooms temporarily held by another client appear gray. A centered lock identifies an inactive room, and an occupancy icon identifies a booked or held room. Choosing an available room of another type opens a confirmation dialog showing its nightly rate. Administrators can manage room states and update room type descriptions, rates and photos. Room numbers, floors, assigned types and the type's physical specifications are fixed.

Edits lock the reservation and the relevant room type. Retained nightly rates and service charges preserve their contracted price snapshots; newly added charges use current catalog prices. Reservation, folio and financial changes commit or roll back together. Rooms and services use `activationStatus` independently of physical room status or service schedules, preserving historical references while excluding inactive options from new bookings.

Clients can open **Modify** from their reservation history or **Edit reservation** from its detail. For a pending or confirmed reservation whose arrival has not passed, the steps cover dates and guests, available room types, services and price review. The application checks ownership before listing available room types and excludes the current reservation from the overlap check. This search does not reserve a room. On confirmation, `PUT /reservations/{id}/client?clientId=...` verifies availability again under the allocation lock and updates the same reservation and folio. Existing payments count toward the new total, with the difference recorded as a balance or refund. If allocation fails, the original stay remains booked. After check-in, the client can only add services.

The client profile links to **Payments & refunds**, a chronological view of payments and refunds across all of that client's reservations. It uses the existing `GET /reservations/history?clientId=...` response, shows approved paid, refunded and net totals, and lets the client filter the records or open the related reservation. The backend checks that the requested client belongs to the authenticated account.

After check-out, the client's reservation card asks for one to five stars and an optional comment of up to 500 characters. `POST /reservations/{id}/rating?clientId=...` checks the owner under the reservation lock and accepts only checked-out stays. Each reservation has at most one rating, so a second attempt returns 409. Reservation details include the saved rating, which the card shows read-only to the client and to staff. The client filter **Awaiting review** lists only checked-out stays without a rating. The card loads its rating component with `@defer`, because only checked-out stays use it.

The landing page ends with a **Reviews** section. The public endpoint `GET /ratings/public` follows `RatingController → RatingService → RatingRepository` and returns the average and total of all ratings, whatever their score, plus the six most recent ratings that have a comment. Each review exposes only the guest's first name and last-name initial ("Emma T."), the score, the comment, the stay's departure month and the room type; a deleted client appears as "Guest". It is the only rating route open without a session, listed with the other public `GET` routes in `SecurityConfig`. The landing loads the section with `@defer (on immediate)`, outside the initial bundle.

When an edit reduces the total below net paid, the difference is allocated to a `MODIFICATION` refund. Existing `PAYMENT` rows remain unchanged. Previous approved refunds are deducted before calculating a new refund, including a later cancellation. Equal totals do not generate refunds. Fully covered pending reservations become confirmed; a price increase on a fully paid reservation creates an outstanding balance and returns it to pending.

**Continue with this room** opens a 15-minute hold in `room_holds` against real time. The same room-type lock protects holds and reservation writes. Availability excludes live holds belonging to other clients. A task removes expired holds every two minutes. **Pay later** creates an unpaid reservation. For an online payment, the server signs a Wompi Checkout URL for the exact amount and date range. An approved payment creates the reservation and folio and removes the hold in one transaction. Full payment confirms the reservation. A partial payment leaves it pending. After expiry, a verified approval still books the selected room if it remains available for those dates. Otherwise, Spring Boot requests a full refund.

**Add card payment** starts a Wompi checkout for an existing reservation via `POST /wompi/reservations/{id}?clientId=...`. The owner, status and balance are checked before checkout and after approval. The minimum is COP 100,000 or the entire remaining balance when it is smaller. Incompatible approved payments are refunded. A valid balance payment creates a `WOMPI` payment on the existing folio. After Wompi checkout, `/profile` displays the payment status while Spring Boot verifies the transaction. Approval refreshes reservation history and shows a link to the reservation.

An operator can choose **Receive cash payment** on a reservation's detail or edit page. On the edit page, the payment applies to the saved balance and leaves unsaved edits intact. `POST /reservations/{id}/cash-payments?operatorId=...` validates the operator and the current balance under the same reservation lock, then records an approved `CASH` payment with that operator. It applies the same amount limits and accepts the exact remaining balance when below COP 100,000. The API sets the method, status and operator from server-side data; values supplied for those fields in the request body are ignored. Wompi and cash payments share the same folio and balance. The folio allocates refunds to cash first, then historical card payments and verified Wompi transactions as applicable.

Verification uses strict frontend type and template checks, translation checks, builds and focused runtime checks. Backend automated tests cover application startup and client repository CRUD and lookups by case-insensitive email and national ID with an isolated H2 database.

Cancellation preserves the reservation, folio, prices, charges and payments. In the same locked transaction, approved payments minus existing approved refunds determine the amount to refund. Client cancellation and staff edits that set the status to `CANCELLED` share the same refund operation. It records `CANCELLATION` refunds. For edits and cancellations, new folio refunds are recorded as `APPROVED` and included in accounting. They create no refund request to Wompi. Existing refund records retain their original status. Staff edits retain their existing charge reconciliation before refunding. Repeated cancellation does not create duplicate refunds. Only pending or confirmed reservations can be cancelled: `PUT /reservations/{id}/cancel` returns 409 for checked-in, checked-out and no-show stays. Permanent staff deletion is a separate operation that removes the associated financial records.

Net paid is approved payments minus approved refunds. Active reservation balances use contracted totals minus net paid; cancelled reservations retain their historical totals but have no outstanding balance. Billing calculations use Java decimal values, while frontend numeric values are for presentation.


## AtlanPlus+ subscriptions

`/profile` and `/atlan-plus` provide the subscription pages. These personalized flows require the authenticated client to own the requested data. All texts are translated into the eight supported languages. Card inputs are transient and never retained.

Administrator and operator client lists mark subscribers with a gold star beside their name in both table and card views. The client detail also shows an AtlanPlus+ membership badge. Administrators and operators can read subscription status for client details, while payment history and subscription changes remain restricted to the owner. Both include subscriptions in the delayed-payment grace period.

Subscription status and receipts load when entering the page or changing the client context. Reload the page to see automatic renewals or cancellations. These screens do not poll subscription data. Payments and cancellations initiated by the client still show their result when completed.

When a client without a subscription opens Book now, a dismissible dialog introduces the 20% benefit and links to `/atlan-plus` with the client context. It appears once per visit and does not reopen between booking steps. Clients with an existing plan, including a delayed plan, do not see the invitation. Checkout itemizes the 20% discount. Discounted totals throughout the application show the larger original price with an ascending diagonal strike and identify the subscription benefit.

- The price is **COP 1,000,000 every 30 days**, paid in full. The initial approved payment, folio and subscription commit together. The first renewal is at midnight on the current application date plus 30 days.
- A row in `subscriptions`, including one marked `DELAYED`, grants **20% off the whole reservation** created while it exists. There is no premium flag on `Client`.
- Reservations persist `discountApplied` and the final `total`, without storing an original-total column. Read responses derive the displayed amount before discount by dividing the final total by 0.80 when the benefit applies, rounded to two decimals. Earlier reservations never acquire the benefit retroactively. Discounted reservations retain it after the plan ends, including for services added later. Edits recalculate the final total from contracted nightly rates and historical service charges, applying 20% once. Details and reservation cards show the discounted total, the calculated original struck through and the benefit label, including cancelled reservations.
- At signup or manual settlement, the client authorizes recurring charges. The Wompi widget collects the card in its own iframe and returns a token. Spring Boot uses that token to register the payment source and charge the first or overdue period. It stores the source identifier in `subscriptions.wompi_payment_source_id` after approval. A due automatic renewal queues one charge against that source. Approval advances the original due date by 30 days. A rejection or an absent source marks the plan `DELAYED` and queues the usual failed-payment email. Emma Thompson is seeded without a source so that her next renewal exercises that path without a Wompi charge.
- After starting the first or overdue charge, the client returns to `/profile`, which displays the payment status and reloads the membership when Spring Boot confirms approval.
- A delayed subscriber keeps the benefit for **72 hours from the failed midnight charge**. An approved manual payment adds a payment to the same folio, stores the authorized source and advances the original due date by 30 days. Otherwise the subscription is deleted at the deadline.
- Voluntary cancellation is available only when `UP_TO_DATE`. A delayed subscriber may pay or let the plan expire. Cancellation and expiry retain folios and payment attempts for accounting. The nullable subscription link is cleared, while `billingClientId` preserves the client's personal payment history. `concept` remains `SUBSCRIPTION` so the invoices can still be classified after the plan is deleted.

| API operation | Result |
| --- | --- |
| `GET /subscriptions?clientId=...` | Current plan, or an empty response when no plan exists. |
| `POST /wompi/subscriptions?clientId=...` | Register a Wompi source and start the first monthly charge. Approval activates the plan and records the paid folio. |
| `POST /wompi/subscriptions/settlement?clientId=...` | Register the authorized source and start a charge for the delayed period. |
| `DELETE /subscriptions?clientId=...` | Cancel an up-to-date subscription, preserving financial history. |
| `GET /subscriptions/history?clientId=...` | Retained subscription receipts and payment attempts, including those from ended plans. |

`SubscriptionService` owns these transactions. Client and subscription locks serialize competing charges, cancellations and manual payments. Subscription payments contribute to approved collections, with separate reservation and subscription figures. Rejected attempts remain in the client's subscription history but are excluded from accounting totals and displays. A rejected renewal queues an email with a PDF explaining the 72-hour grace period. If the deadline expires without payment, the automatic cancellation queues a separate email explaining the loss of benefits and inviting the client to subscribe again.

On a fresh demonstration database, `proyectodevicers@gmail.com` can sign in with Google or with email and password. The account starts with an up-to-date AtlanPlus+ subscription, a paid first period, a renewal date of January 1, 2027 and no Wompi payment source.

## Wompi configuration

Spring Boot reads `wompi_public_key`, `wompi_private_key`, `wompi_event_secret` and `wompi_integrity_secret` from `Springboot-Backend/.env` or the process environment. `WOMPI_ENVIRONMENT` defaults to `sandbox` and requires the matching test credentials. Set `FRONTEND_URL` to the frontend origin for checkout returns. The temporary `WOMPI_EVENTS_URL` value is `https://backend.example.invalid/wompi/events`. When the backend is deployed, set the public URL ending in `/wompi/events` and register it in the Wompi Sandbox dashboard. Setting the environment variable alone does not register the webhook.

The webhook verifies the event signature and fetches the transaction using the private key before applying the reference, amount and currency. A locked `wompi_payments` row serializes duplicate notifications with results from the checkout return and scheduled checks. An uncertain refund response requires reconciliation before issuing another refund. Checkout returns and card tokenization do not expose private credentials.

When both the frontend and the Sandbox checkout return are on localhost, Angular opens the Wompi payment widget because Web Checkout blocks the localhost return URL. The widget uses the signed checkout values and forwards the transaction ID to `/profile`, where the backend verifies it with Wompi. With a public return URL, reservations and balances use Wompi Web Checkout.

## Application clock and Control time

The administrator menu and dashboard include **Control time** at `/admin/<adminId>/control-time`. It shows the application datetime, a future datetime input and advancement progress. No backwards adjustment, pause or reset control is offered. Check-in and check-out remain manual actions governed by the application date.

`TimeService` is the backend's single source of current date/time, initialized in the `America/Bogota` zone. Angular obtains it through `ApplicationTimeService` before rendering and polls it every 500 ms for calendars, validation and displays. Booking dates and subscription deadlines use the hotel clock. Real time governs card expiry, room holds and Wompi processing.

`POST /time/advance?adminId=...` receives `{ "destination": "2027-01-15T10:30:00" }`. `GET /time` returns the current datetime, destination, progress and processing state. Normal day-change checks run once per second. Requesting an advance publishes an application event that starts a separate Spring scheduler task with a 20 ms delay between completed steps. That fast task is cancelled on completion or failure and does not run while idle. Each step reaches the next midnight or the exact destination if earlier. Full days require one step, giving an approximate upper rate of 50 virtual days per real second before processing overhead. `TimeCoordinator` closes no-show reservations and commits processing for each due subscription before continuing. Wompi charge results are applied asynchronously. The coordinator then creates the day’s notification reminders. Both scheduled paths are serialized to avoid overlapping daily operations. This is a Spring scheduled coordinator, **not a database trigger**.

Other user operations remain available while time advances. Outside acceleration, the clock returns real time in the application zone plus an in-memory `Duration` offset, initially zero. At the destination, it recalculates the total offset from real time and continues at normal speed from that future instant. Further advances replace that total offset without counting earlier advances twice. No timer updates the clock every 20 ms outside acceleration and no `nanoTime` anchor is used. Restarting the backend clears the clock offset. The file-backed profile retains the data, and `DataLoader` populates demonstration data when the database is empty. The periodic coordinator runs only in the normal `default` profile, not in integration tests. If processing fails, the clock stops with a visible error and a later forward request retries the unfinished events.

## Operator front desk

At each application midnight, pending or confirmed reservations whose departure date has arrived become `NO_SHOW` if no check-in occurred. The same reconciliation runs after demonstration data loads at startup. These closed reservations remain visible in history as no-shows, with their original totals, folios and payments preserved. No automatic charge or refund is generated, and editing, cancellation and additional payments are unavailable. Checked-in, checked-out and cancelled reservations remain unchanged. The rule also runs at every intermediate midnight during Control time acceleration.

After signing in, operators land on the front desk at `/operator`; their profile is at `/operator/profile`. `GET /front-desk` follows `FrontDeskController → FrontDeskServiceImpl → repositories` and returns four lists for the server date in one read-only, repeatable-read transaction:

| List | Contents |
| --- | --- |
| Arrivals | Pending and confirmed reservations whose check-in is today or earlier and whose check-out has not arrived. Late arrivals are flagged. |
| In-house guests | Checked-in reservations, nearest departure first. |
| Pending departures | Checked-in reservations whose check-out date is today or has passed. |
| Rooms to prepare | Active rooms in `CLEANING` or `MAINTENANCE`. Rooms assigned to a pending arrival come first. |

Each stay includes its balance, computed like the reservation detail: contracted total minus net paid. The board shows an action only when it should succeed, and the server validates it again:

| Action | Rule | Effect |
| --- | --- | --- |
| `PUT /reservations/{id}/check-in` | Confirmed reservation whose stay includes today, with its room `AVAILABLE`. | Reservation `CHECKED_IN`, room `OCCUPIED`. |
| `PUT /reservations/{id}/check-out` | Checked-in reservation with a zero balance. | Reservation `CHECKED_OUT`, room `CLEANING`. A room in `MAINTENANCE` keeps that status. |
| `PUT /rooms/{id}/ready` | Room in `CLEANING` or `MAINTENANCE`. | `AVAILABLE`, or `OCCUPIED` while a guest is still checked in. |

Check-in and check-out lock the reservation like the other reservation changes. Rooms being cleaned remain bookable; only `MAINTENANCE` excludes a room from availability. Pending arrivals and departures with a balance link to the reservation detail with `?from=front-desk`, where the operator can receive a cash payment and return to the board. The board reloads after every action, so changes made by other operators appear and stale actions show the server's reason.

The staff reservation form still changes the status manually without touching the room status; administrators adjust rooms from **Rooms** when needed. `DataLoader` adds reservations ATL-2026-0014 to ATL-2026-0019 with dates relative to the startup day, so the board always shows arrivals, in-house guests, departures with and without a balance and a room being cleaned before an arrival.

## Janitor and laborer portal

`WORKER` stores the hotel's cleaning and maintenance staff with a required `type`: `JANITOR` or `LABORER`. Clients, administrators, operators, janitors and laborers sign in through the same Angular form, which submits one request to `/auth/login`. Account emails are unique across clients and staff.

After signing in, a worker lands on `/worker`. `GET /workers/{id}/rooms` follows `WorkerController → WorkerServiceImpl → FrontDeskServiceImpl` and returns the same "rooms to prepare" rows as the operator board, filtered by the worker type:

| Type | Rooms shown | Action |
| --- | --- | --- |
| `JANITOR` | Active rooms in `CLEANING` | **Mark as clean** |
| `LABORER` | Active rooms in `MAINTENANCE` | **End maintenance** |

The server derives the room status from the worker type, so the client cannot request the other list. Rooms assigned to a pending arrival come first and show **Guest arriving**. Both actions call the existing `PUT /rooms/{id}/ready`, and the list reloads after each one. The portal has no profile page or other sections. `DataLoader` creates `janitor1@atlansuites.com` to `janitor3@atlansuites.com` (`Janitor2026!`) and `laborer1@atlansuites.com` to `laborer2@atlansuites.com` (`Laborer2026!`). In a fresh demonstration database, rooms 4101, 4106 and 4506 start in cleaning, and rooms 4401 and 4501 start in maintenance.

Administrators manage workers from **Workers** at `/admin/workers`, with the same list, card view, detail, form and delete flow as operators. The list can be filtered by type. `GET /workers`, `POST /workers`, `PUT /workers/{id}` and `DELETE /workers/{id}` follow `WorkerController → WorkerServiceImpl → WorkerRepository`. The password is required only on creation and is kept on update. A duplicate staff email returns `409` on the email field. A worker profile references its user account. Deleting the last profile for an account also removes that account, while shared accounts are retained. The worker pages are lazy-loaded, and the administrator section bar now appears from 2100 px wide, the width needed by the longest language. Below that width, the sections open from **Menu**.

## In-app notifications

Signed-in clients see a bell in the public header, and staff see one in the administration header. The badge counts unread notifications, and the panel lists the 30 most recent. Each notification links to the related screen: the reservation or its card in the profile, AtlanPlus+, the front desk, the worker board, the operator or the staff chat. Opening one marks it as read, and **Mark all as read** clears the area. The administration header shows the area being used: administrator pages show `ADMIN`, the front desk `OPERATOR` and the worker board `JANITOR` or `LABORER`.

| Area | Notifications |
| --- | --- |
| Client | Reservation received or confirmed, payment received, payment reminders three days and one day before arrival, arrival reminder, changes, cancellation or deletion by the hotel, new balance due, refund, check-in, departure day, check-out with an invitation to rate the stay and no-show. AtlanPlus+ start, upcoming renewal, renewal, rejected payment, last day of the grace period, expiry and cancellation. New email awaiting confirmation. |
| Operators | Room ready for today's arrival, today's arrival room in maintenance, cash refund to hand over, new or cancelled arrival for today or tomorrow, services added by an in-house guest and arrival today with a pending balance. Chat messages, photos and hearts from their administrator. |
| Janitors | Room to clean, marked urgent when a guest arrives today. |
| Laborers | Room to repair, marked urgent when a guest is inside or arrives today. |
| Administrators | Cash payment received by one of their operators, recorded refund and operator assigned to them. Chat messages, photos and hearts from their operators. |

- Client notifications go to the owner of the reservation or subscription, including the results of the client's own actions.
- Staff notifications go to every account with that role, each with its own copy and read state. The staff member who caused the event does not receive it.
- Cash payments and operator assignments notify only the administrator in charge of that operator. Refunds notify all administrators.
- Each fact produces one notification per recipient. A payment that completes a pending reservation sends "confirmed" instead of "payment received", a staff edit that cancels sends the cancellation notice, and a staff edit without changes sends nothing.

`NOTIFICATION` stores one row per recipient with its area (`audience`), type, creation time from the application clock and read time. It also copies the values its message needs: reservation code, room number, guest or operator name, amount, balance, relevant date and detail. The reservation ID is kept without a foreign key, so a notification remains readable after the reservation changes or is deleted. Services create notifications inside the transaction of the operation that causes them, so both commit or roll back together. Angular translates the title (`enums.notificationType.<TYPE>`) and the message (`notifications.messages.<TYPE>`) and formats dates and amounts in the current language.

`DailyNotificationService` creates the date-based reminders: payment and arrival reminders, departure day, arrivals with a pending balance, upcoming AtlanPlus+ renewal, last day of the grace period and urgent rooms for today's arrivals. `TimeCoordinator` calls it in one transaction as the last step of each processed application day, and once for the current day at startup. During Control time acceleration, only the destination day creates reminders, so intermediate days do not leave outdated notices.

| API operation | Result |
| --- | --- |
| `GET /notifications?audience=CLIENT` | Unread count and the 30 most recent notifications of the signed-in account in that area. |
| `PUT /notifications/{id}/read` | Marks one of the account's notifications as read and returns its area's updated list. Another account's notification returns 404. |
| `PUT /notifications/read-all?audience=CLIENT` | Marks the area's unread notifications as read and returns the updated list. |

The backend takes the account from the JWT and requires `audience` to be one of its roles; otherwise it returns 403. In Angular, `NotificationService` reads the list when the bell appears and then every 3 seconds while the tab is visible (`timer` with `exhaustMap`). A hidden tab stops polling and reads again as soon as it becomes visible. Notifications that arrive while the page is open also appear for six seconds as a toast below the bell; signing in never replays older ones. It shares one stream per area (`share` with a `ReplaySubject`) and discards it when no component uses it, so a new session never shows the previous account's list. The front desk and the worker board reuse that stream through `arrivals` (built with `pairwise`) and reload their lists when a new notification arrives, without polling separately. The bell is loaded with `@defer (on immediate)`, outside the initial bundle.

## Staff chat

Administrators and operators have a **Messages** section in the staff menu. An administrator sees the operators in their charge on the left, most recent activity first, with the last message and an unread counter, and the selected conversation on the right; on phones the list and the conversation take turns, with a back arrow. An operator sees a single conversation with their administrator. The operator detail page shows **Send message** only to the administrator in charge.

- Messages carry text (up to 1,000 characters), a photo or both. Angular reduces each photo to at most 1,600 px and re-encodes it as JPEG in the browser before sending. The server reads only the image header (format and size, without decoding it), accepts JPEG or PNG up to 2 MB and stores the bytes in the database (`CHAT_PHOTO`, `bytea` on PostgreSQL), because Render's disk does not survive deploys. Photos are downloaded with the JWT and shown as local object URLs; selecting one enlarges it.
- **Seen**: opening the conversation marks the other side's messages as read, and the last own message shows *Sent* or *Seen*.
- **Hearts**: the recipient of a message can react with a heart (button beside the bubble, or double-click). The sender sees it on their bubble.
- **Notifications**: each message, photo or new heart creates one notification for the other side (`CHAT_MESSAGE`, `CHAT_PHOTO`, `CHAT_REACTION`); they accumulate, one per event. Opening the conversation marks them as read, and the bell shows no toast for the conversation already on screen. Administrator notifications open `/admin/messages/{operatorId}` and operator notifications open `/operator/messages`.
- The conversation belongs to the operator (`CHAT_MESSAGE.operator_id`). When an operator is reassigned, the new administrator sees the whole history, each message signed with the name of whoever wrote it (`sender_name`), and the previous administrator loses access. Deleting the operator deletes the conversation and its photos.

Real time uses polling, like the bell. While the tab is visible, Angular asks every 2 seconds only for what is new (`after`, the last received ID), the seen position (`seenUpTo`) and the hearts of the messages on screen (`since`); a hidden tab stops polling. The administrator's list refreshes on the same cycle. A conversation opens with its latest 50 messages, and **Earlier messages** loads 50 more without moving the reading position. `/admin/messages` and `/admin/messages/:operatorId` share one route (`staffChatMatcher`), so switching conversations does not reload the list. The page is lazy-loaded.

| API operation | Result |
| --- | --- |
| `GET /chats` | Conversations of the signed-in administrator (one per operator in their charge) or operator. |
| `GET /chats/{operatorId}/messages?after=&before=&since=` | Latest page, an older page or only the new messages, with `seenUpTo` and `heartedIds`. |
| `POST /chats/{operatorId}/messages` | Multipart form with `body`, `photo` or both. |
| `PUT /chats/{operatorId}/read` | Marks the other side's messages as seen and the conversation's notifications as read. |
| `PUT` and `DELETE /chats/{operatorId}/messages/{messageId}/heart` | Adds or removes the recipient's heart. Reacting to an own message returns 409. |
| `GET /chats/{operatorId}/messages/{messageId}/photo` | The photo, cached privately by the browser for one day. |

`SecurityConfig` limits `/chats/**` to `ADMIN` and `OPERATOR`, and `ResourceAccessService.requireChatParticipant` only admits the operator of the conversation and their current administrator; any other account receives 403. The side of each message comes from the JWT, never from the request. `DataLoader` seeds two conversations for Administrator 1: with Operator 01 (an unread question and its notification) and with Operator 06 (an unread reminder for the operator). The Postman collection has a **Chat del personal** folder.

## Seasonal decorations

The hotel stationery shows one static, single-color, fine-line ornament on special days: a gift bow whose ribbon follows the S of the monogram (birthday), a three-curve pumpkin with stem and leaf (Halloween), a pine sprig with a star (Christmas) and a seven-ray firework fan (New Year). The originals are the SVG files in `Angular-Frontend/public/images/ornaments/`, drawn in the PDF masthead gold (`#dfbd8c`) on a transparent background. `make -C Angular-Frontend ornaments` exports them with headless Chrome to the PNG files in `Springboot-Backend/src/main/resources/pdf/ornaments/`, so the web and the PDFs use the same drawings.

| Hotel date | Ornament |
| --- | --- |
| The account's saved birthday | Gift bow (takes priority over a holiday) |
| 31/10 | Pumpkin |
| 24/12 and 25/12 | Pine sprig |
| 31/12 and 01/01 | Firework |
| Any other day | None |

`DecorationCalendar` is the only calendar. It always uses the hotel date from `TimeService` (`America/Bogota`), so the Control time clock also moves the ornaments. A birthday saved as 29/02 is celebrated on 28/02 in non-leap years. Clients give an optional day and month (`users.birthday_month`, `users.birthday_day`, no year) when they create the account (email registration or Google sign-up) and can change or clear it in **Edit profile**; the staff client form shows the same field. Month and day go together or not at all: `POST /clients`, `PUT /clients/{id}` and `POST /auth/google` accept `birthdayMonth` and `birthdayDay`, an incomplete pair or an impossible date such as 31/04 returns 400 on that field, and an update without them clears the saved birthday.

The ornament sits in the lower corner of the lobby photo at the end of the reading line: bottom right, or bottom left in Arabic and Hebrew. It is 88 px wide on desktop and 56 px on phones, decorative (`alt=""`) and away from the title. `/` keeps redirecting each signed-in role to its area, while `/hotel` shows the same landing page with or without a session; the menu, footer and "Go to the hotel" links point to `/hotel` and its sections. The anonymous landing only receives the public holiday, which travels in the public `GET /time` response (`holiday`) that Angular already polls. With a session, `DecorationService` asks `GET /account/decoration` for the account's ornament and asks again when the hotel day, the session or the birthday preference changes, without reloading the page.

On a celebration day the landing page shows a modal greeting card with the celebration's ornament, a translated message and, when signed in, the account's first name ("Happy birthday, Emma!"). Visitors without a session get the holiday card. When a birthday coincides with a holiday, the birthday card appears first. Closing it with **Thank you** or Escape reveals the holiday card. Each card appears once per celebration, day and account while the app stays open. Reloading starts a new visit. The card is loaded with `@defer`, outside the initial bundle.

The demo account Emma Thompson starts with a December 25 birthday when `DataLoader` initializes an empty database. On that day she sees her birthday card followed by the Christmas card.

The header and footer logos fade in, grow slightly and settle in 1.6 s (`logo-reveal` in `styles.scss`). The header logo animates when the landing page opens, and the footer logo animates when it scrolls into view. The animation changes only `opacity` and `scale`. The gold badge over the hotel video stays visible with the video. The greeting card waits 2 s so its backdrop appears after the header logo animation. Reduced-motion settings skip both the logo and card animations.

The reservation receipt (`ReservationPdfService`) and the rejected AtlanPlus+ renewal notice (`SubscriptionPaymentNoticeService`) use the reservation or subscription holder's ornament on the hotel date the document is generated. The accounting report (`AccountingPdfService`) only uses holidays. The PNG is embedded from local resources once, at 16 mm in the free right end of the masthead on the first page, without moving the title, amounts or charts. An email attachment already queued keeps the ornament it was generated with.

## Where to find us and guest countries

The landing page ends, just before the footer, with **Where to find us**: one map with two views. **See the hotel** opens on Atlan Suites' fictitious location on the Marina Bay waterfront in Singapore, marked with a gold Atlan Suites pin. **Our guests' locations** flies to a world view with one gold point per country represented among the guests; choosing a point, or the country in the list below the map, zooms in on that country and shows its name without moving the page. The map spans the full width of the section, and the hotel's area, description and an OpenStreetMap link sit in the section heading. The **Singapore** text in the footer links to `/hotel#location-section`.

Clients have an optional **country of origin** (`client.country_code`, ISO 3166-1 alpha-2). `ZZ`, the code ISO reserves for private use and CLDR uses for an unknown region, means "not specified" and is the default. Email registration, Google sign-up, **Edit profile** and the staff client form show the same select, with country names from `Intl.DisplayNames` in the active language. `POST /clients`, `PUT /clients/{id}` and `POST /auth/google` accept `countryCode`; a code outside the 249 ISO codes Java knows returns 400 on that field, and an update without it sets the country back to `ZZ`, like the other replaced profile fields.

A reservation stores how many of its guests come from each country in `RESERVATION_GUEST_ORIGIN` (`reservation_id`, `country_code`, `guests`). Its primary key is the reservation and the country, so a country can appear only once per reservation, and the rows always add up to `guestCount`:

| Event | Effect on the guest origins |
| --- | --- |
| New booking | Every guest takes the country of the client who booked (`ZZ` if not specified). |
| Guest count edited (client or staff) | New guests take the holder's country. Fewer guests remove `ZZ` first, then the holder's country, then the largest remaining countries. |
| Check-in, check-out or a status correction | No change: only the reservation status changes, so nobody is counted twice. |
| Holder corrects their country | Pending, confirmed and checked-in stays move the guests counted under the old country to the new one, merging with an existing row. Finished stays keep the country they were recorded with. |
| Reservation saved without origins | Its guests count as `ZZ`. The historical `DataLoader` reservations work this way. |

`GET /guest-countries/public` is public (listed with the other public `GET` routes in `SecurityConfig`) and follows `GuestCountryController → GuestCountryService → ReservationRepository`. The database sums the guests per country over `CHECKED_IN` and `CHECKED_OUT` stays, and the response contains only the codes of the represented countries, alphabetically: `{"countries":["AR","AU","BR",…]}`. It never includes counts, names, dates, reservation data or `ZZ`. Angular places each code with a local coordinate catalog (`hotel-location/country-centers.ts`). `DataLoader` gives the demo clients fictitious countries and adds six group stays with mixed origins: five finished or in progress (14 countries on the map) and one confirmed group that will appear after check-in.

`HotelLocationComponent` is loaded with `@defer (on immediate)`, and an `IntersectionObserver` with a 600 px margin downloads MapLibre (`import('maplibre-gl')`), its stylesheet and the OpenFreeMap Positron style only when the section approaches the viewport. `angular.json` emits `maplibre-gl.css` without injecting it and copies MapLibre's worker to `/maplibre/`. The map is created outside Angular's zone, recolored with the hotel palette from CSS variables (dark "Tinta" or light "Bruma", repainted when the theme changes without a reload) and shows place names in the page language. Its controls, cooperative-gesture hints and marker labels come from Transloco through MapLibre's `locale` option, and the OpenFreeMap / OpenMapTiles / OpenStreetMap attribution stays visible. The country list is plain HTML: it works with the keyboard and screen readers and remains available, as text, when WebGL, the style or the library cannot load.

## Booking assistant

The landing page has a gold **Plan your stay** button in the lower corner (lower left in Arabic and Hebrew). It appears only after the visitor scrolls past the hero and the hotel video, so those sections keep their look. It opens a chat panel (full screen on phones) where guests describe their stay in their own words. The assistant checks the hotel clock, searches availability, lists services and quotes with the existing booking rules; it never creates, confirms or pays reservations.

`POST /assistant/chat` is public and follows `AssistantController → BookingAssistantService → GeminiClient`. The server keeps no conversation: Angular sends the last messages, the page language and the selection it is showing. Gemini decides which tool to call, and Spring runs it:

| Tool | Runs |
| --- | --- |
| `get_hotel_time` | `TimeService`, the same clock Control time advances. The hotel date is also in the instructions, so "next weekend" is read from it. |
| `search_availability` | `BookingService.listAvailableRoomTypes`, with the same date, capacity and room rules as `/book-now`. |
| `list_services` | The active service catalog. |
| `quote_stay` | `BookingService.quoteReservation`. |

`quote_stay` uses the client of the current session, read from the JWT by `ResourceAccessService.actingUserId()`; a `clientId` sent by the model is ignored. A signed-in AtlanPlus+ client therefore gets the 20% benefit, and an anonymous visitor gets the public price. Business errors such as "at most 6 guests" go back to the model as tool results so it can explain them. The response separates the model's `reply` from `selection`, the last real quote of that turn. Angular draws the price card and **Continue booking** only from `selection`, so the model never decides an amount. The button opens `/book-now?step=checkout&…` with the selection in the URL, where the existing flow quotes again, confirms and takes payment. Without a session, the client guard sends the visitor to `/login?returnUrl=…` (internal paths only), and email or Google sign-in returns to the selection.

Each message allows at most five tool rounds; the last round forbids tools so the model must answer. The model's turns go back unchanged, including Gemini 3's `thoughtSignature`. `AssistantRateLimiter` allows 20 messages per visitor (account or IP) every 10 minutes, because the free-tier quota is shared by the whole project. If Gemini is unreachable, out of quota or has no key, the endpoint returns 503 and the panel says the assistant is unavailable; the rest of the site keeps working. Free-tier content may be used by Google to improve its products, so the assistant never asks for names, documents or card data.

Configuration: locally, put the key in `Springboot-Backend/.env` as `GEMINI_API_KEY=…` (ignored by Git); in a deployed backend, set `GEMINI_API_KEY` in its environment. `GEMINI_MODEL` and `GEMINI_BASE_URL` override the server defaults. The test profile leaves the key empty, and `BookingAssistantServiceTestMock` simulates Gemini, so tests never call Google.

## Reporting and Apache ECharts

Accounting uses **[Apache ECharts 6.1.0](https://echarts.apache.org/handbook/en/basics/import/)** directly. The accounting route is lazy-loaded, keeping its chart code outside the initial application bundle. Only the required pie, line and bar charts, SVG renderer, grid, graphic, tooltip, legend, zoom, toolbox and accessibility modules are registered.

`accounting-chart-options.ts` converts aggregate DTOs into chart options. `AnalyticsChartComponent` owns the ECharts instance and its lifecycle. It initializes rendering outside Angular's zone, resizes through `ResizeObserver`, honors reduced-motion preferences and disposes the instance and observer on destruction. Tooltips use `richText` rather than HTML. Legends, segment selection and timeline zoom provide interaction; the toolbox restores the view and exports SVG images. Chart texts come from the translation dictionaries, and each chart starts with the ECharts locale of the current language, which writes its generated accessible description. Semantic tables expose the same aggregate values without relying on charts.

Administrators can download a Spanish PDF with the eight statistics and four charts currently displayed. Angular captures the rendered charts, including visible zoom and selections, and sends those images with the displayed summary to `POST /accounting/pdf`. The administrator-only endpoint validates the images and produces a report from this browser snapshot. The report contains aggregates rather than individual transactions and does not update accounting records.

`GET /accounting?from=2026-01-01&to=2027-12-31` follows `AccountingController → AccountingServiceImpl → AccountingRepository`. `AccountingDashboard` contains only financial totals, status counts, monthly trend points, rankings and stay averages. Database-side aggregation avoids transferring individual reservations or financial movements to Angular.

The service uses a read-only repeatable-read transaction. Timestamp predicates use an inclusive start and exclusive next-day end. H2 `DATE_TRUNC` groups the trend by calendar month, and the service fills missing months with zero. Partial-month counts remain restricted to the requested dates. H2 `DATEDIFF` computes contracted nights.

Financial sums use payment and refund movement dates. Reservation cohorts use creation dates. Status distribution includes pending, confirmed and checked-in reservations, with percentages computed over those three states. Rankings and stay averages exclude cancelled reservations. Service values come from historical folio charge snapshots, and separate correlated sums prevent payment/refund joins from multiplying amounts.

These aggregates are current snapshots over retained records. Net collections are not profit, scheduled nights are not measured occupancy, and deleting records affects later reports.

## Database model

Hibernate maps users, accommodation, reservations, subscriptions, services, folios, payments, refunds, ratings and notifications to H2. A reservation has its own folio. A subscription has a folio per billed period, with multiple payment attempts when needed. Each folio stores a required `concept` enum (`RESERVATION` or `SUBSCRIPTION`) and a required final `total`. Reservation edits keep that folio total synchronized with the contracted reservation amount, including its historical discount. Folio links to reservations and subscriptions are nullable to support subscription invoices and retained history after a plan ends. A subscription folio keeps its original `billingDate`, even when `Payment.paidAt` records a later manual payment. Each reservation has at most one rating. Each client has a country of origin (`ZZ` when not specified), and `RESERVATION_GUEST_ORIGIN` stores each reservation's guests per country, one row per country. Each notification belongs to one user account and is deleted with it; the reservation data it shows are copied values rather than a foreign key. Staff chat messages belong to an operator and are deleted with them; a chat photo shares its message's key and is deleted with it. `USERS` stores each account’s email, BCrypt password, preferred language and optional birthday (day and month only). `ROLES` contains `ADMIN`, `OPERATOR`, `CLIENT`, `JANITOR` and `LABORER`, and `USER_ROLES` links accounts to roles. Client, administrator, operator and worker profiles reference a user through `user_id`. Worker `type` decides which rooms the worker sees and determines its corresponding role.

![Atlan Suites entity–relationship diagram](readme-assets/entity-relationship.png)

The diagram source is [`entity-relationship.puml`](readme-assets/entity-relationship.puml). It uses PlantUML's built-in layout engine, without Graphviz. The diagram is wider than PlantUML's default 4096 px limit, so the command raises it to avoid cropping:

```bash
java -DPLANTUML_LIMIT_SIZE=8192 -jar plantuml.jar -tpng readme-assets/entity-relationship.puml
```

The development datasource is `jdbc:h2:file:./data/atlan-suites`, relative to `Springboot-Backend/`, with username `sa` and an empty password. The default profile uses `hibernate.ddl-auto=create`, so each backend startup recreates the mapped tables and reloads the demonstration data. Local changes are lost on restart. Git ignores the local database (`*.mv.db`) and its trace files (`*.trace.db`). The isolated test profile still uses `create-drop`. `DataLoader` supplies demonstration data under the `default` and `postgres` profiles. The H2 console is exposed at `/h2` in that profile. Spring Security allows explicitly public routes and limits private routes by role. CORS is centralized in `CorsConfig.java` for the local frontend, `https://atlansuites.com`, and the project’s Firebase Hosting origins. It also applies to security responses. H2 remains publicly accessible for local development and must not be exposed in production. The filter chain currently disables CSRF and frame-options headers. JWT request validation and ownership checks are active for protected operations.

For a retained database under the `postgres` profile, `DataLoader` recognizes the previous five-type layout, reassigns reservations to the corresponding new types without changing their identifiers or financial snapshots, and replaces the old room inventory in the same transaction. If it cannot keep a reservation in its original type without overlapping another reservation, it rolls back the inventory migration. Starting an empty database in the normal demonstration mode instead loads the new layout and its demonstration reservations directly.

The floor plan examples cover check-in on December 8 and checkout on December 10, 2026. In the application profiles, the loader books rooms 4001, 4003 and 4102 for demonstration guests when those rooms are available and deactivates rooms 4006, 4104 and 4203 when they have no upcoming or ongoing reservations. A second batch covers check-in on January 5 and checkout on January 7, 2027, with confirmed reservations for rooms 4002, 4003, 4004, 4102 and 4105. Both batches are applied once per database and skip rooms unavailable for the selected dates.

The subscription examples give Emma an up-to-date plan and Liam a delayed plan with an approved initial invoice and a rejected renewal attempted at today's midnight. The Devicers demo account starts with an up-to-date plan whose first renewal is January 1, 2027. Emma's additional reservation `ATL-2026-0020` has a fully paid 20% benefit, while her earlier reservations stay unchanged. Every seeded reservation and subscription folio has its concept and final total populated. The delayed example can be paid immediately or allowed to expire by advancing three days in Control time.

`application.properties` defines independent `default`, `test`, and `postgres` profile sections with Spring Boot's `#---` document separators and `spring.config.activate.on-profile`. Without an active profile, Spring uses `default`. Spring integration test classes activate `test` with `@ActiveProfiles("test")`, selecting `jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1`. The H2 profiles use the same logging and API settings. The periodic subscription coordinator is excluded from the test profile. The test profile changes the application name to `atlan-suites-testdb`, the datasource to the isolated memory database, and the enabled H2 console path to `/testdb` (available when running a web server with that profile). The test database exists only in the test JVM and never opens the application database file. Repository tests use `@AutoConfigureTestDatabase(replace = NONE)` to retain the profile datasource, and `@DataJpaTest` rolls back each test transaction. The full-context test verifies the memory database URL and the absence of `DataLoader`.

The `postgres` profile uses PostgreSQL with `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` environment variables. Set `SPRING_PROFILES_ACTIVE=postgres` in the deployment environment. Use the Supabase session pooler JDBC URL with TLS (for example, `jdbc:postgresql://<pooler-host>:5432/postgres?sslmode=require`), and keep credentials outside the repository. This profile loads the existing demonstration data on an empty database and uses `ddl-auto=update`. Because `update` does not change existing columns, `PostgresSchemaUpdater` rewrites the `notification.type` check constraint with the current `NotificationType` values at every startup, so new notification types, such as the chat ones, can be saved in an existing database. PostgreSQL compatibility and production readiness must be verified before deployment.

An administrator can reset the PostgreSQL demonstration database from the admin panel. After confirmation, `POST /panel/reset-database` deletes the known application data and reloads `DataLoader` in one transaction. A failure rolls the database changes back. Successful resets invalidate existing sessions on the backend instance. This deletes local payment records but does not change transactions held by Wompi. Perform the reset when no other users or payment operations are active. The operation is unavailable outside the `postgres` profile.

The Firebase Hosting workflow builds and deploys Angular on pushes to `main` that change `Angular-Frontend/` or the Firebase workflow itself. The [backend checks workflow](.github/workflows/backend-check.yml) runs `make check` on pushes to `main` when `Springboot-Backend/` or the backend workflow changes. It runs the Spring Boot unit and integration tests and excludes the Selenium E2E package. To run the browser cases locally, use `make -C Springboot-Backend e2e`. Render uses `Springboot-Backend/` as its root directory and **After CI Checks Pass** for automatic deploys from `main`. A failed check blocks that commit's automatic backend deploy.

## Visual assets

Application assets remain under `Angular-Frontend/public/`. README illustrations and the database diagram source remain under `readme-assets/`.

![Atlan Suites color palette](readme-assets/atlan-suites-color-palette.jpeg)

## Local development and verification

### Correos de reserva, cambio de correo y recuperación

El backend encola correos al crear una reserva, cambiar la dirección de correo del perfil, solicitar recuperación y rechazar una renovación de AtlanPlus+. En el rechazo adjunta un PDF con el importe y el plazo de 72 horas para regularizar el pago. Si el plazo vence sin pago, se encola otro correo informando la cancelación y ofreciendo contratar de nuevo el plan. El perfil normal habilita SMTP por defecto y necesita una contraseña configurada. El perfil de pruebas mantiene los envíos desactivados.

Los clientes pueden iniciar sesión con su contraseña justo después de registrarse. Esto también aplica a las cuentas que antes tenían pendiente la confirmación inicial. Cambiar el correo en el perfil exige confirmar el nuevo buzón antes de volver a iniciar sesión con la contraseña. Para ese caso, el formulario de acceso ofrece **Reenviar confirmación de cambio de correo**. También ofrece **Recuperar contraseña**. Las cuentas de Google aprovechan el correo que Google ya verificó. No se envía la contraseña actual ni una contraseña nueva por correo.

Las contraseñas se guardan con BCrypt. Los enlaces tienen 32 bytes aleatorios; `account_token` guarda un resumen SHA-256, propósito, cliente, correo y caducidad. La confirmación dura 24 horas y la recuperación 30 minutos, medidos con hora real para que Control time no los invalide. Son de un solo uso y cambiar la contraseña invalida las otras recuperaciones pendientes. Los reenvíos se limitan a uno por minuto por cuenta, correo y propósito. Las solicitudes de recuperación o reenvío responden igual para correos existentes e inexistentes.

La tabla `outgoing_mail` guarda los mensajes pendientes dentro de la transacción que cambia la dirección de correo o crea la reserva. El envío comienza después de guardar los datos: revisa cada 15 segundos, procesa lotes de hasta 10 y hace hasta cinco intentos con esperas crecientes. Un fallo SMTP conserva la reserva y su mensaje pendiente. Los enlaces caducados no se envían; se solicita otro desde la interfaz. Los mensajes agotados permanecen pendientes de revisión en la tabla y no se reintentan indefinidamente. Tras enviar, se borran el contenido y el adjunto de esa fila. Como en otras colas SMTP, un fallo entre la aceptación del servidor y la confirmación local puede ocasionar un envío duplicado.

El PDF incluye código, cliente, habitación, fechas, huéspedes, servicios, descuento, total contratado, pagos y saldo al crear la reserva. Desde el detalle de una reserva también se puede descargar su comprobante actualizado con los pagos y reembolsos registrados. El servidor verifica que el cliente sea propietario de la reserva o que la solicite personal autorizado. No se presenta una reserva pendiente como pagada. Se genera en el backend con OpenHTMLtoPDF y PDFBox a partir de la plantilla XHTML `Springboot-Backend/src/main/resources/pdf/reservation.html` y sus estilos `reservation.css`. Incorpora una fuente libre y admite varias páginas. El comprobante y los mensajes se redactan en español; las pantallas de cuenta tienen traducción en los ocho idiomas.

La firma del JWT requiere `JWT_SECRET`, una clave de al menos 32 bytes codificada en Base64. Puede generarse con `openssl rand -base64 32` y guardarse en `Springboot-Backend/.env` como `JWT_SECRET=<clave>`, o configurarse como variable de entorno. Conserva esta clave privada y fuera de Git. Cambiarla invalida los tokens emitidos con la anterior.

La contraseña puede configurarse en `Springboot-Backend/.env`, excluido de Git. Spring importa ese archivo opcional al arrancar desde `Springboot-Backend/`. El formato es el de un archivo de propiedades Java y no necesita comillas:

```properties
spring.mail.password=CONTRASENA_DE_APLICACION
```

Como alternativa, `SPRING_MAIL_PASSWORD` proporciona la contraseña mediante una variable de entorno y tiene prioridad sobre el archivo local. Configura estas variables **antes de iniciar el backend** en la misma terminal. Sustituye los valores de ejemplo por los de tu proveedor SMTP y no compartas contraseñas:

```powershell
# PowerShell: ejemplo genérico para SMTP con STARTTLS, normalmente puerto 587.
$env:MAIL_ENABLED="true"
$env:MAIL_FROM="atlansuites@gmail.com"
$env:SMTP_HOST="smtp.gmail.com"
$env:SMTP_PORT="587"
$env:SMTP_USERNAME="atlansuites@gmail.com"
$env:SPRING_MAIL_PASSWORD="CONTRASENA_SMTP_DEL_PROVEEDOR"
$env:FRONTEND_URL="http://localhost:4200"
.\mvnw.cmd spring-boot:run
```

```bash
# Linux: utiliza el mismo conjunto de variables, adaptado a tu cuenta remitente.
export MAIL_ENABLED=true
export MAIL_FROM='atlansuites@gmail.com'
export SMTP_HOST='smtp.gmail.com'
export SMTP_PORT=587
export SMTP_USERNAME='atlansuites@gmail.com'
export SPRING_MAIL_PASSWORD='CONTRASENA_SMTP_DEL_PROVEEDOR'
export FRONTEND_URL='http://localhost:4200'
./mvnw spring-boot:run
```

`SMTP_AUTH` y `SMTP_STARTTLS` son `true` por defecto; solo se desactivan para un servidor local de captura sin autenticación. En producción, `FRONTEND_URL` debe ser la dirección HTTPS pública del frontend. El remitente debe estar autorizado por el proveedor. No se utiliza el secreto OAuth del inicio de sesión con Google para enviar correo. El perfil `test` desactiva los envíos incluso si existen variables SMTP en el equipo.

La API de correo expone `GET /account-email/config` y los `POST /account-email/forgot`, `/resend`, `/verify` y `/reset`. El reenvío se aplica a cambios de correo pendientes. La pantalla `/account-email` recibe los enlaces y requiere pulsar un botón para confirmar el correo nuevo o guardar la contraseña nueva. Los tokens se retiran de la barra del navegador al abrir la pantalla. Los enlaces de confirmación y recuperación funcionan independientemente de la sesión de acceso.

### Inicio de sesión con Google

El portal de clientes permite entrar con el botón oficial de Google. El backend verifica la firma, el emisor, el vencimiento, el destinatario y el correo verificado del ID token con la biblioteca de Google. No se necesita un secreto OAuth para este flujo.

Configuración local:

1. Crea o selecciona un proyecto en [Google Auth Platform](https://console.cloud.google.com/auth/overview).
2. Configura el nombre de la aplicación, el correo de soporte y la audiencia en Google Auth Platform. Si la aplicación está en modo de prueba, añade las cuentas que usarás como usuarios de prueba.
3. Crea un cliente OAuth de tipo **Aplicación web**. Añade `http://localhost` y `http://localhost:4200` a **Orígenes autorizados de JavaScript**. Este flujo usa un callback JavaScript, por lo que no necesita un URI de redirección.
4. Copia el ID terminado en `.apps.googleusercontent.com` y, desde `Springboot-Backend`, inicia el backend en la misma terminal PowerShell:

```powershell
# Sustituye este ejemplo por tu identificador público real de Google.
$env:GOOGLE_CLIENT_ID="TU_ID.apps.googleusercontent.com"
.\mvnw.cmd spring-boot:run
```

5. Inicia Angular como de costumbre y abre la página de acceso en `http://localhost:4200`. Selecciona Google y una cuenta autorizada.

El perfil de desarrollo incluye un ID público de Google predeterminado y `GOOGLE_CLIENT_ID` permite reemplazarlo. Si no hay un ID configurado para el perfil activo, el acceso tradicional sigue disponible. El frontend obtiene el ID público desde `GET /auth/google/config` y envía el token mediante `POST /auth/google`; no guarda el token de Google en la URL ni en almacenamiento del navegador. Tras verificarlo, el backend emite el JWT propio de la aplicación y Angular lo guarda en `localStorage`.

En el primer acceso se precargan el nombre y apellido disponibles en el token verificado de Google; el cliente puede corregirlos y completa cédula y teléfono. Si Google omite algún nombre, se solicita manualmente. El correo y la foto opcional provienen exclusivamente del token verificado. La columna opcional y única `client.google_subject` conserva la identidad estable de Google; editar el perfil no la borra. Se genera una contraseña aleatoria que no se comunica al usuario, por lo que esa cuenta accede con Google. Los tokens nunca se guardan como contraseñas.

Una cuenta existente con el mismo Gmail o correo Workspace verificado se vincula a Google. Para cuentas Google con correos de proveedores externos no se realiza una vinculación automática: deben usar su contraseña local. Esto sigue las [indicaciones de Google sobre verificación de identidad](https://developers.google.com/identity/gsi/web/guides/verify-google-id-token). Los accesos posteriores usan la identidad estable, aunque cambie el correo en Google.

El acceso tradicional y el de Google emiten el mismo tipo de JWT. El filtro valida las peticiones que lo incluyen y carga los roles actuales de la base de datos. Angular envía el token mediante un interceptor y usa guards para la navegación. El backend comprueba la propiedad de los recursos en las operaciones protegidas. La base de desarrollo conserva los datos y las vinculaciones de Google entre reinicios.

La prueba manual con una cuenta real requiere configurar el ID anterior. Para validar: entrar con una cuenta nueva, completar el perfil, repetir el acceso y comprobar que vuelve al mismo cliente; verificar también que cédulas repetidas y datos inválidos se rechazan. Documentación oficial de [configuración de Google](https://developers.google.com/identity/gsi/web/guides/get-google-api-clientid).

Requirements: an Angular 19-compatible Node.js version, npm, a complete JDK 17 or later and Make. The frontend uses its local CLI, and the backend uses Maven Wrapper.

Run each application in a separate terminal from the repository root:

```bash
make -C Springboot-Backend serve
```

```bash
make -C Angular-Frontend serve
```

The frontend Makefile installs locked dependencies with `npm ci` when needed. The backend Makefile resolves `JAVA_HOME` from `javac` unless overridden. When `lsof` is available, it detects an existing process using the project's H2 file before starting a second backend instance.

| Command | Verification |
| --- | --- |
| `make -C Angular-Frontend check` | TypeScript checking, translation check and production build. |
| `make -C Springboot-Backend check` | Clean Maven verification with unit and integration tests. Use `make -C Springboot-Backend e2e` for the browser tests. |

Run only the backend tests with `./mvnw test` from `Springboot-Backend/`. Test packages mirror the `controller`, `repository` and `service` folders, each split into `Integration` and `Mock`. Empty test folders contain `.gitkeep`. The reservation service suites cover the same 12 scenarios each: listing all reservations, listing by client, counting by room and service, unlinking a client, and reading a reservation summary. Integration tests use real Spring services and H2 with transaction rollback. Mockito tests instantiate the service with simulated collaborators and assert returned results and exceptions without a database or explicit mock interaction checks. MockitoExtension manages the mocks, so these cases do not need an `@AfterEach` method. BookingService has three matching cases per suite: creating with an available room, assigning another room when one overlaps, and rejecting creation when all rooms of the selected type overlap. The integration suite checks real overlap filtering and persisted reservations and folios. The Mockito suite simulates availability and billing results. No additional boundary-date case is included. Together with the 13 client repository cases, five accounting repository cases, five client controller cases, the startup case and the two Selenium E2E cases, the backend suite contains 56 tests. Running the full suite requires Angular on port `4200` and port `8080` free. Surefire retains its default naming patterns and also discovers `*TestMock` classes. Its test JVM loads the Mockito agent explicitly from the Maven-managed dependency, avoiding runtime self-attachment. The frontend does not retain automated test sources or test-only dependencies. The frontend defaults to port `4200` and the backend to `8080`; `SERVER_PORT` overrides the backend port, while Angular development builds target `http://localhost:8080` and production builds target the Render backend. The production URL is defined in `src/app/config/backend-origin.production.ts`.

### Selenium end-to-end test

`Springboot-Backend/src/test/java/com/example/demo/e2e/ReservationE2ETest.java` drives the real Angular interface from Java with Selenium, ChromeDriver, WebDriverManager **5.4.1**, JUnit Jupiter and AssertJ. Selenium versions come from Spring Boot's dependency management. `selenium-support` supplies `WebDriverWait` and `ExpectedConditions`. Element lookup uses IDs and the reservation-card class, without XPath or fixed sleeps.

Start Angular in one terminal:

```bash
make -C Angular-Frontend serve
```

Then run both E2E cases in another terminal:

```bash
make -C Springboot-Backend e2e
```

Chrome must be installed. WebDriverManager downloads a compatible driver on first use, which requires an internet connection. The test opens Chrome by default. To run without a browser window:

```bash
make -C Springboot-Backend e2e MAVEN_ARGS=-De2e.headless=true
```

The test runs in slow motion so it can be followed on screen, including from an IDE without extra configuration. It pauses 1000 ms before each browser action (open a page, click, clear or type) and keeps the last screen open for three pauses before Chrome closes. Change `PAUSE_MILLIS` in the class to adjust the default, or override it with `-De2e.pause`. Use `0` for full speed with no fixed sleeps:

```bash
make -C Springboot-Backend e2e MAVEN_ARGS=-De2e.pause=0
```

The pause uses Selenium's `EventFiringDecorator` and a `WebDriverListener` from `selenium-support`, with no additional dependencies.

Without Make, run `./mvnw -Dtest=ReservationE2ETest test` from `Springboot-Backend/`. Add `-De2e.headless=true` for headless execution or `-De2e.pause=0` for full speed. The class can also be run directly from an IDE.

The test starts its own Spring server on **8080**, the existing port of the `test` profile, matching Angular's HTTP service URLs. Keep that port free; do not start the normal backend alongside the test. H2 uses `jdbc:h2:mem:e2edb;DB_CLOSE_DELAY=-1`, a separate in-memory database for this class, without a network port. This avoids sharing data with the other tests' `testdb` when running the whole suite. The application database under `data/` is not opened. `@ActiveProfiles("test")` excludes the normal `DataLoader` and activates `DataLoaderTest`, which creates one room type and two active, available rooms (901 and 902), with no clients, services or reservations. `@DirtiesContext(BEFORE_EACH_TEST_METHOD)` rebuilds the test context and schema before the case.

The browser starts at the landing page, opens registration, submits an invalid email and verifies its exact validation message and that no client was saved. It corrects the same form, signs in immediately, reaches the new client's profile, and books a three-night stay starting seven days after the application date. It then books the same room type for another three-night stay shifted by one day. Both bookings use **Pay later**, without additional services. The test verifies the assigned room numbers in the detail screens, the two reservations in the profile, and the availability count dropping from two rooms to one. A read-only repository query also verifies that the first assigned room is unavailable for the second stay and that neither room remains available during the shared nights.

### Segunda E2E

`ReservationCheckoutE2ETest.java` comprueba el acceso de un cliente existente, la revisión de su reserva
por un operador en otra pestaña, check-in, dos servicios, cobro del saldo y check-out.
Requiere Angular en `http://localhost:4200` y el puerto `8080` libre. Desde `Springboot-Backend`,
ejecutar `./mvnw -Dtest=ReservationCheckoutE2ETest test` (Windows: `mvnw.cmd`).
El inicializador exclusivo está en `src/test/java/com/example/demo/e2e/ReservationCheckoutDataLoader.java`.
`make e2e` ejecuta los dos casos. Los detalles de ejecución están al inicio de cada clase.

- [Application](http://localhost:4200)
- [Swagger UI](http://localhost:8080/swagger-ui/index.html)
- [OpenAPI JSON](http://localhost:8080/v3/api-docs)
- [Figma design](https://www.figma.com/design/AzKmb3UaMsc4t8JZCZXiL4/AtlanSuites?node-id=0-1)
