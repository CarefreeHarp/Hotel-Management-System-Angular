# Atlan Suites

![Atlan Suites logo](readme-assets/atlan-suites-logo.jpeg)

Hotel management application built with Angular and Spring Boot. It supports public accommodation and service catalogs, reservations with optional services, simulated card payments and refunds, client reservation history, staff management, an operator front desk board, administrator reporting and AtlanPlus+ subscriptions with an accelerated application clock.

## Technology stack

| Area | Technologies and purpose |
| --- | --- |
| Frontend | Angular 19 standalone components, Angular Router, TypeScript 5.7 and SCSS. Client-side rendering, with SSR disabled. |
| Reactive state | RxJS 7.8 for HTTP composition, route-driven reads and local component events. |
| Translations | Transloco 8.4 with JSON dictionaries per language; Angular locale data formats dates, numbers and currency. |
| Charts | Apache ECharts 6.1.0, imported directly without an Angular wrapper. |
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
    dto/                            API read models and reporting aggregates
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
      Integration/                  ReservationServiceTest and BookingServiceTest with real JPA/H2
      Mock/                         ReservationServiceTestMock and BookingServiceTestMock with Mockito
readme-assets/                      README images and PlantUML diagram source
```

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

Read DTOs and repository projections select the fields needed by each screen instead of returning complete persistence graphs. Java dates use ISO strings in Angular, with date-only values kept as `YYYY-MM-DD`. TypeScript models use explicit enum values matching Java and optional properties for absent data. Strict null checking, `noUncheckedIndexedAccess`, `exactOptionalPropertyTypes` and Angular strict template checking are enabled.

API resources use paths such as `/clients`, `/rooms` and `/reservations`, without an `/api` prefix. Controllers allow the fixed development origin `http://localhost:4200`. API errors carry `status`, `error`, `message`, `path` and optional `fieldErrors`; shared frontend helpers map field errors and page-loading failures into the interface.

The application currently uses route identifiers as user context rather than authenticated sessions or role guards. Administrator and operator routes organize the interface but do not constitute an authorization boundary. Payments and refunds are simulated, with no external payment gateway.

## Angular composition and reactive state

`AppComponent` contains `RouterOutlet`. Routed pages coordinate data loading and navigation, shared components live under `components/`, and components used by only one page live under that page. Templates and SCSS remain in external files. Public pages compose the shared header and footer where their implemented design uses them. Staff pages use the administration header.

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

Booking navigation uses an explicit `step` query parameter. The draft persists across steps, and date changes invalidate dependent selections. Card data is sent in the request body and never placed in the URL, stored or returned. Static files under `public/` are served from the frontend root, for example `/icons/wallet.png`.

## Translations

The interface is available in English, Spanish, French, Portuguese, Simplified Chinese, Russian, Arabic and Hebrew. **Language** at the end of the public header menu lists the available languages and marks the current one. Choosing another language saves its code in `localStorage` (`atlan-language`) and reloads the page; the saved choice applies to every page, including the staff area. This is the only value the application keeps in browser storage.

`app.config.ts` reads the saved language before Angular starts. It configures Transloco, sets `LOCALE_ID` (for example `en-US`, `es-CO` or `ar`) and, before the first render, loads the dictionary and that language's Angular locale data, so the date, number and currency pipes follow the language. Locale data is downloaded only for the chosen language, keeping it out of the initial bundle. Arabic and Hebrew also set `dir="rtl"` on the page, and flex and grid layouts mirror automatically. English is the fallback: a key missing from another dictionary shows its English text.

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
| `ReservationBillingService` | Folios, historical charge snapshots, simulated payments and refunds. |
| `BookingPaymentValidator` | Validation of transient card inputs. |

Creation locks the selected room type inside the transaction and rechecks overlapping non-cancelled reservations before assigning a physical room. Availability uses strict overlap boundaries, allowing one stay to begin on another's checkout date. The room count returned by `GET /reservations/available-room-types` is a search snapshot, not an allocation guarantee.

Edits lock the reservation and the relevant room type. Retained nightly rates and service charges preserve their contracted price snapshots; newly added charges use current catalog prices. Reservation, folio and financial changes commit or roll back together. Rooms and services use `activationStatus` independently of physical room status or service schedules, preserving historical references while excluding inactive options from new bookings.

Clients can open **Modify** from their reservation history or **Edit reservation** from its detail. `PUT /reservations/{id}/client?clientId=...` changes dates, guest count and selected services for pending or confirmed reservations whose arrival has not passed. The server checks the reservation owner and preserves the booked room type, owner and status; payment coverage can update the status automatically. Availability and capacity are checked again when saving. The form previews the new total and any refund.

The client profile links to **Payments & refunds**, a chronological view of payments and refunds across all of that client's reservations. It uses the existing `GET /reservations/history?clientId=...` response, shows approved paid, refunded and net totals, and lets the client filter the records or open the related reservation. The current URL-based client context applies to this page as well.

When an edit reduces the total below net paid, the difference is recorded as an approved `MODIFICATION` refund. Existing `PAYMENT` rows remain unchanged. Previous approved refunds are deducted before calculating a new refund, including a later cancellation. Equal totals do not generate refunds. Fully covered pending reservations become confirmed; a price increase on a fully paid reservation creates an outstanding balance and returns it to pending.

**Add card payment** in the client reservation detail reuses the booking card form. `POST /reservations/{id}/payments?clientId=...` accepts an amount and transient card details, validates the owner and the current balance under the reservation lock, and inserts a new approved `CARD` payment. Cancelled and checked-out reservations cannot receive payments, nor can pending or confirmed stays whose departure date has arrived. Checked-in guests can pay until check-out, including on the departure day or after an overdue departure. The usual minimum is COP 100,000; if the remaining balance is smaller, it must be paid in full. Overpayments are rejected. Paying the full balance marks the folio paid and confirms a pending reservation. Card data is neither persisted nor returned. These are simulated operations under the existing URL-based user context, not a payment gateway or authenticated session.

An operator can choose **Receive cash payment** on a reservation's detail page. `POST /reservations/{id}/cash-payments?operatorId=...` validates the operator and the current balance under the same reservation lock, then records an approved `CASH` payment with that operator. It applies the same amount limits and accepts the exact remaining balance when below COP 100,000. The API sets the method, status and operator from server-side data; values supplied for those fields in the request body are ignored. Card and cash payments share the folio and reduce one balance. If a later edit or cancellation requires a refund, cash paid is returned as `CASH` first and any remainder as `CARD`, with both methods recorded in `REFUND`.

Verification uses strict frontend type and template checks, translation checks, builds and focused runtime checks. Backend automated tests cover application startup and client repository CRUD and lookups by case-insensitive email and national ID with an isolated H2 database.

Cancellation preserves the reservation, folio, prices, charges and payments. In the same locked transaction, approved payments minus existing approved refunds determine the amount to refund. Client cancellation and staff edits that set the status to `CANCELLED` share the same refund operation. It records approved `CANCELLATION` refunds with no operator and empty notes, returning cash first and then card payments as described above. Staff edits retain their existing charge reconciliation before refunding. Repeated cancellation does not create duplicate refunds. Permanent staff deletion is a separate operation that removes the associated financial records.

Net paid is approved payments minus approved refunds. Active reservation balances use contracted totals minus net paid; cancelled reservations retain their historical totals but have no outstanding balance. Billing calculations use Java decimal values, while frontend numeric values are for presentation.


## AtlanPlus+ subscriptions

`/profile?auth=<clientId>` shows the current plan or **Subscribe to AtlanPlus+**. `/atlan-plus?auth=<clientId>` presents the offer, concise policies, the reused card-payment form and subscription receipts. All texts are translated into the eight supported languages. Card inputs are transient and never retained.

Administrator and operator client lists mark subscribers with a gold star beside their name in both table and card views. The client detail also shows an AtlanPlus+ membership badge. Both include subscriptions in the delayed-payment grace period.

Subscription status and receipts load when entering the page or changing the client context. Reload the page to see automatic renewals or cancellations. These screens do not poll subscription data. Payments and cancellations initiated by the client still show their result when completed.

When a client without a subscription opens Book now, a dismissible dialog introduces the 20% benefit and links to `/atlan-plus` with the client context. It appears once per visit and does not reopen between booking steps. Clients with an existing plan, including a delayed plan, do not see the invitation. Checkout itemizes the 20% discount. Discounted totals throughout the application show the larger original price with an ascending diagonal strike and identify the subscription benefit.

- The simulated price is **COP 1,000,000 every 30 days**, paid in full. The initial approved payment, folio and subscription commit together. The first renewal is at midnight on the current application date plus 30 days.
- A row in `subscriptions`, including one marked `DELAYED`, grants **20% off the whole reservation** created while it exists. There is no premium flag on `Client`.
- Reservations persist `discountApplied` and the final `total`, without storing an original-total column. Read responses derive the displayed amount before discount by dividing the final total by 0.80 when the benefit applies, rounded to two decimals. Earlier reservations never acquire the benefit retroactively. Discounted reservations retain it after the plan ends, including for services added later. Edits recalculate the final total from contracted nightly rates and historical service charges, applying 20% once. Details and reservation cards show the discounted total, the calculated original struck through and the benefit label, including cancelled reservations.
- Each renewal creates a folio and a simulated card payment with equal probabilities of `APPROVED` and `REJECTED`. An approval advances the original due date by 30 days. A rejection leaves it unchanged and marks the subscription `DELAYED`, without daily retries.
- A delayed subscriber keeps the benefit for **72 hours from the failed midnight charge**. A valid manual payment adds an approved attempt to the same folio and advances the original due date by 30 days. Otherwise the subscription is deleted at the deadline.
- Voluntary cancellation is available only when `UP_TO_DATE`. A delayed subscriber may pay or let the plan expire. Cancellation and expiry retain folios and payment attempts for accounting. The nullable subscription link is cleared, while `billingClientId` preserves the client's personal payment history. `concept` remains `SUBSCRIPTION` so the invoices can still be classified after the plan is deleted.

| API operation | Result |
| --- | --- |
| `GET /subscriptions?clientId=...` | Current plan, or an empty response when no plan exists. |
| `POST /subscriptions?clientId=...` | Validate the simulated card and exact amount, then create the subscription and first paid folio atomically. |
| `POST /subscriptions/payments?clientId=...` | Settle the delayed period on its existing folio. |
| `DELETE /subscriptions?clientId=...` | Cancel an up-to-date subscription, preserving financial history. |
| `GET /subscriptions/history?clientId=...` | Retained subscription receipts and payment attempts, including those from ended plans. |

`SubscriptionService` owns these transactions. Client and subscription locks serialize competing charges, cancellations and manual payments. Subscription payments contribute to approved collections, with separate reservation and subscription figures. Rejected attempts remain in the client's subscription history but are excluded from accounting totals and displays. The email warning about rejected renewals is **not implemented** and remains a TODO in `AGENTS.md`.

## Application clock and Control time

The administrator menu and dashboard include **Control time** at `/admin/<adminId>/control-time`. It shows the application datetime, a future datetime input and advancement progress. No backwards adjustment, pause or reset control is offered. Check-in and check-out remain manual actions governed by the application date.

`TimeService` is the backend's single source of current date/time, initialized in the `America/Bogota` zone. Angular obtains it through `ApplicationTimeService` before rendering and polls it every 500 ms for calendars, validation and displays. Neither booking validation nor card expiry uses the browser's independent current date.

`POST /time/advance?adminId=...` receives `{ "destination": "2027-01-15T10:30:00" }`. `GET /time` returns the current datetime, destination, progress and processing state. Normal day-change checks run once per second. Requesting an advance publishes an application event that starts a separate Spring scheduler task with a 20 ms delay between completed steps. That fast task is cancelled on completion or failure and does not run while idle. Each step reaches the next midnight or the exact destination if earlier. Full days require one step, giving an approximate upper rate of 50 virtual days per real second before processing overhead. `TimeCoordinator` closes no-show reservations and calls the transactional subscription processor for each due client before continuing. Both scheduled paths are serialized to avoid overlapping daily operations. This is a Spring scheduled coordinator, **not a database trigger**.

Other user operations remain available while time advances. Outside acceleration, the clock returns real time in the application zone plus an in-memory `Duration` offset, initially zero. At the destination, it recalculates the total offset from real time and continues at normal speed from that future instant. Further advances replace that total offset without counting earlier advances twice. No timer updates the clock every 20 ms outside acceleration and no `nanoTime` anchor is used. Restarting the backend clears the offset and, with the existing `create-drop` setting and `DataLoader`, recreates the demonstration dataset. The periodic coordinator runs only in the normal `default` profile, not in integration tests. If processing fails, the clock stops with a visible error and a later forward request retries the unfinished events.

## Operator front desk

At each application midnight, pending or confirmed reservations whose departure date has arrived become `NO_SHOW` if no check-in occurred. The same reconciliation runs after demonstration data loads at startup. These closed reservations remain visible in history as no-shows, with their original totals, folios and payments preserved. No automatic charge or refund is generated, and editing, cancellation and additional payments are unavailable. Checked-in, checked-out and cancelled reservations remain unchanged. The rule also runs at every intermediate midnight during Control time acceleration.

After signing in, operators land on the front desk at `/operator/:operatorId`; their profile is at `/operator/:operatorId/profile`. `GET /front-desk` follows `FrontDeskController → FrontDeskServiceImpl → repositories` and returns four lists for the server date in one read-only, repeatable-read transaction:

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

## Reporting and Apache ECharts

Accounting uses **[Apache ECharts 6.1.0](https://echarts.apache.org/handbook/en/basics/import/)** directly. The accounting route is lazy-loaded, keeping its chart code outside the initial application bundle. Only the required pie, line and bar charts, SVG renderer, grid, graphic, tooltip, legend, zoom, toolbox and accessibility modules are registered.

`accounting-chart-options.ts` converts aggregate DTOs into chart options. `AnalyticsChartComponent` owns the ECharts instance and its lifecycle. It initializes rendering outside Angular's zone, resizes through `ResizeObserver`, honors reduced-motion preferences and disposes the instance and observer on destruction. Tooltips use `richText` rather than HTML. Legends, segment selection and timeline zoom provide interaction; the toolbox restores the view and exports SVG images. Chart texts come from the translation dictionaries, and each chart starts with the ECharts locale of the current language, which writes its generated accessible description. Semantic tables expose the same aggregate values without relying on charts.

`GET /accounting?from=2026-01-01&to=2027-12-31` follows `AccountingController → AccountingServiceImpl → AccountingRepository`. `AccountingDashboard` contains only financial totals, status counts, monthly trend points, rankings and stay averages. Database-side aggregation avoids transferring individual reservations or financial movements to Angular.

The service uses a read-only repeatable-read transaction. Timestamp predicates use an inclusive start and exclusive next-day end. H2 `DATE_TRUNC` groups the trend by calendar month, and the service fills missing months with zero. Partial-month counts remain restricted to the requested dates. H2 `DATEDIFF` computes contracted nights.

Financial sums use payment and refund movement dates. Reservation cohorts use creation dates. Status distribution includes pending, confirmed and checked-in reservations, with percentages computed over those three states. Rankings and stay averages exclude cancelled reservations. Service values come from historical folio charge snapshots, and separate correlated sums prevent payment/refund joins from multiplying amounts.

These aggregates are current snapshots over retained records. Net collections are not profit, scheduled nights are not measured occupancy, and deleting records affects later reports.

## Database model

Hibernate maps users, accommodation, reservations, subscriptions, services, folios, payments, refunds and ratings to H2. A reservation has its own folio. A subscription has a folio per billed period, with multiple payment attempts when needed. Each folio stores a required `concept` enum (`RESERVATION` or `SUBSCRIPTION`) and a required final `total`. Reservation edits keep that folio total synchronized with the contracted reservation amount, including its historical discount. Folio links to reservations and subscriptions are nullable to support subscription invoices and retained history after a plan ends. A subscription folio keeps its original `billingDate`, even when `Payment.paidAt` records a later manual payment. Ratings belong to reservations.

![Atlan Suites entity–relationship diagram](readme-assets/entity-relationship.png)

The diagram source is [`entity-relationship.puml`](readme-assets/entity-relationship.puml). It uses PlantUML's built-in layout engine, without Graphviz:

```bash
java -jar plantuml.jar -tpng readme-assets/entity-relationship.puml
```

The development datasource is `jdbc:h2:file:./data/atlan-suites`, relative to `Springboot-Backend/`, with username `sa` and an empty password. The current `hibernate.ddl-auto=create-drop` configuration recreates the schema for the application lifecycle; the file datasource does not imply durable data across restarts. `DataLoader` supplies demonstration data only under `@Profile("default")`. The H2 console is exposed at `/h2` in that profile.

The subscription examples give Emma an up-to-date plan and Liam a delayed plan with an approved initial invoice and a rejected renewal attempted at today's midnight. Emma's additional reservation `ATL-2026-0020` has a fully paid 20% benefit, while her earlier reservations stay unchanged. Every seeded reservation and subscription folio has its concept and final total populated. The delayed example can be paid immediately or allowed to expire by advancing three days in Control time.

`application.properties` defines two complete, independent `default` and `test` profile sections without shared properties with Spring Boot's `#---` document separators and `spring.config.activate.on-profile`. Without an active profile, Spring uses `default`. Spring integration test classes activate `test` with `@ActiveProfiles("test")`, selecting `jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1`. Both profiles retain the same persistence, logging and API settings. The periodic subscription coordinator is excluded from the test profile. The test profile changes the application name to `atlan-suites-testdb`, the datasource to the isolated memory database, and the enabled H2 console path to `/testdb` (available when running a web server with that profile). The test database exists only in the test JVM and never opens the application database file. Repository tests use `@AutoConfigureTestDatabase(replace = NONE)` to retain the profile datasource, and `@DataJpaTest` rolls back each test transaction. The full-context test verifies the memory database URL and the absence of `DataLoader`.

## Visual assets

Application assets remain under `Angular-Frontend/public/`. README illustrations and the database diagram source remain under `readme-assets/`.

![Atlan Suites color palette](readme-assets/atlan-suites-color-palette.jpeg)

## Local development and verification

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
| `make -C Springboot-Backend check` | Maven clean verification lifecycle, including the E2E test; requires Angular on port `4200` and port `8080` free. |

Run only the backend tests with `./mvnw test` from `Springboot-Backend/`. Test packages mirror the `controller`, `repository` and `service` folders, each split into `Integration` and `Mock`. Empty test folders contain `.gitkeep`. The reservation service suites cover the same 12 scenarios each: listing all reservations, listing by client, counting by room and service, unlinking a client, and reading a reservation summary. Integration tests use real Spring services and H2 with transaction rollback. Mockito tests instantiate the service with simulated collaborators and assert returned results and exceptions without a database or explicit mock interaction checks. MockitoExtension manages the mocks, so these cases do not need an `@AfterEach` method. BookingService has three matching cases per suite: creating with an available room, assigning another room when one overlaps, and rejecting creation when all rooms of the selected type overlap. The integration suite checks real overlap filtering and persisted reservations and folios. The Mockito suite simulates availability and billing results. No additional boundary-date case is included. Together with the 13 client repository cases, five accounting repository cases, five client controller cases, the startup case and the two Selenium E2E cases, the backend suite contains 56 tests. Running the full suite requires Angular on port `4200` and port `8080` free. Surefire retains its default naming patterns and also discovers `*TestMock` classes. Its test JVM loads the Mockito agent explicitly from the Maven-managed dependency, avoiding runtime self-attachment. The frontend does not retain automated test sources or test-only dependencies. The frontend defaults to port `4200` and the backend to `8080`; `SERVER_PORT` overrides the backend port, while frontend HTTP service URLs currently target `http://localhost:8080`.

### Selenium end-to-end test

`Springboot-Backend/src/test/java/com/example/demo/e2e/ReservationE2ETest.java` drives the real Angular interface from Java with Selenium, ChromeDriver, WebDriverManager **5.4.1**, JUnit Jupiter and AssertJ. Selenium versions come from Spring Boot's dependency management. `selenium-support` supplies `WebDriverWait` and `ExpectedConditions`. Element lookup uses IDs and the reservation-card class, without XPath or fixed sleeps.

Start Angular in one terminal:

```bash
make -C Angular-Frontend serve
```

Then run the use case in another terminal:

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

The pause uses Selenium's `EventFiringDecorator` and a `WebDriverListener` from `selenium-support`, with no additional dependencies. Slow mode also applies when `make check` runs the full suite, adding about 35 seconds.

Without Make, run `./mvnw -Dtest=ReservationE2ETest test` from `Springboot-Backend/`. Add `-De2e.headless=true` for headless execution or `-De2e.pause=0` for full speed. The class can also be run directly from an IDE.

The test starts its own Spring server on **8080**, the existing port of the `test` profile, matching Angular's HTTP service URLs. Keep that port free; do not start the normal backend alongside the test. H2 uses `jdbc:h2:mem:e2edb;DB_CLOSE_DELAY=-1`, a separate in-memory database for this class, without a network port. This avoids sharing data with the other tests' `testdb` when running the whole suite. The application database under `data/` is not opened. `@ActiveProfiles("test")` excludes the normal `DataLoader` and activates `DataLoaderTest`, which creates one room type and two active, available rooms (901 and 902), with no clients, services or reservations. `@DirtiesContext(BEFORE_EACH_TEST_METHOD)` rebuilds the test context and schema before the case.

The browser starts at the landing page, opens registration, submits an invalid email and verifies its exact validation message and that no client was saved. It corrects the same form, reaches the new client's profile, and books a three-night stay starting seven days after the application date. It then books the same room type for another three-night stay shifted by one day. Both bookings use **Pay later**, without additional services. The test verifies the assigned room numbers in the detail screens, the two reservations in the profile, and the availability count dropping from two rooms to one. A read-only repository query also verifies that the first assigned room is unavailable for the second stay and that neither room remains available during the shared nights.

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
