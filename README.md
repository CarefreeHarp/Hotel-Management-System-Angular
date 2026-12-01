# Atlan Suites - 🏆 **1st Place - Best Project in Web Development**

A hotel management platform from Pontificia Universidad Javeriana for guest reservations, payments, and staff operations.

Our team built Atlan Suites over six months and won for its functionality, UI/UX, fit with client requirements, and business value. [Watch the demo](https://youtu.be/BN3Ca2IR-vU?si=yGs2OH4mgUh-AN8R)

## Technologies

| Area | Implementation |
| --- | --- |
| Frontend | **Angular 19**, TypeScript, SCSS, Angular Router, and **RxJS**. Standalone components render the public site, guest booking flow, and staff portal. **Transloco** provides eight interface languages, and **MapLibre GL JS** displays the hotel location. |
| Backend | **Spring Boot 4.1**, Java, Spring MVC, and **Spring Data JPA**. REST controllers validate requests, services enforce business rules and transactions, and repositories handle persistence. **Spring Security** uses JWTs, roles, and resource ownership. **Springdoc OpenAPI** exposes Swagger UI. |
| Data | **H2** for local development and isolated integration tests. **PostgreSQL on Supabase** for the deployed app. The data model covers room availability, reservations, folios, payments, refunds, and subscriptions. |
| Reservations and payments | The booking flow checks dates and availability, lets guests select rooms and services, and supports partial or full payments. **Wompi** handles online payments, refunds, and recurring **AtlanPlus+** subscriptions. The backend verifies webhooks before applying payment results. |
| AI and reporting | **Gemini** uses booking tools to check availability and quote stays. Staff can manage reservations and room status. The admin dashboard shows financial and booking trends and exports a PDF report. |
| CI/CD and testing | **GitHub Actions** runs Spring Boot unit and integration tests and deploys Angular to **Firebase Hosting**. **Render** deploys the Dockerized backend after the checks pass. The project also has **Selenium** end-to-end tests for the booking flow. |

The backend runs on a free hosting plan and may take a moment to start. [Open atlansuites.com](https://atlansuites.com)

## Screenshots

| Home | Room details |
| --- | --- |
| <img src="readme-assets/screenshots-en/home.webp" width="540" alt="Home" /> | <img src="readme-assets/screenshots-en/room-detail.webp" width="540" alt="Room details" /> |

| Choose your dates | Available room types |
| --- | --- |
| <img src="readme-assets/screenshots-en/booking-dates.webp" width="540" alt="Choose your dates" /> | <img src="readme-assets/screenshots-en/room-selection.webp" width="540" alt="Available room types" /> |

| Floor plan | Selected room |
| --- | --- |
| <img src="readme-assets/screenshots-en/booking-floor.webp" width="540" alt="Floor plan" /> | <img src="readme-assets/screenshots-en/booking-room-preview.webp" width="540" alt="Selected room" /> |

| Optional services | Payment options |
| --- | --- |
| <img src="readme-assets/screenshots-en/booking-services.webp" width="540" alt="Optional services" /> | <img src="readme-assets/screenshots-en/booking-checkout.webp" width="540" alt="Payment options" /> |

| Guest reservations | AtlanPlus+ |
| --- | --- |
| <img src="readme-assets/screenshots-en/guest-reservations.webp" width="540" alt="Guest reservations" /> | <img src="readme-assets/screenshots-en/membership-payments.webp" width="540" alt="AtlanPlus+" /> |

| Hotel services | Accounting dashboard |
| --- | --- |
| <img src="readme-assets/screenshots-en/service-catalog.webp" width="540" alt="Hotel services" /> | <img src="readme-assets/screenshots-en/accounting.webp" width="540" alt="Accounting dashboard" /> |

## Run locally

Use **Node.js 22**, npm, a **JDK 17 or later**, and Make. Run these commands from the repository root in separate terminals.

```bash
make -C Springboot-Backend serve
make -C Angular-Frontend serve
```

Open [localhost:4200](http://localhost:4200). The backend runs on port 8080 and recreates the local H2 database with demo data on startup. [Swagger UI](http://localhost:8080/swagger-ui/index.html)

For AI and online payments, set `GEMINI_API_KEY` and the Wompi sandbox credentials in `Springboot-Backend/.env` or the backend environment.
