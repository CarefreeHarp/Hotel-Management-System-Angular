package com.example.demo.e2e;

import com.example.demo.entities.Room;
import com.example.demo.repository.ClientRepository;
import com.example.demo.repository.OutgoingMailRepository;
import com.example.demo.repository.RoomRepository;
import com.example.demo.repository.RoomTypeRepository;
import com.example.demo.service.TimeService;
import io.github.bonigarcia.wdm.WebDriverManager;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.events.EventFiringDecorator;
import org.openqa.selenium.support.events.WebDriverListener;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

/**
 * Caso completo desde la landing: registro inválido, corrección y dos reservas cruzadas.
 * Requiere Angular en http://localhost:4200; Spring arranca la API de pruebas en el puerto 8080.
 * Ejecutar: ./mvnw -Dtest=ReservationE2ETest test
 * Corre en cámara lenta (1 segundo antes de cada acción). A velocidad normal: ./mvnw -Dtest=ReservationE2ETest -De2e.pause=0 test
 */
@SpringBootTest(webEnvironment = SpringBootTest
    .WebEnvironment
    .DEFINED_PORT, properties = {
        "server.port=8080",
        "spring.datasource.url=jdbc:h2:mem:e2edb;DB_CLOSE_DELAY=-1",
        "app.mail.enabled=false"
})
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext
    .ClassMode
    .BEFORE_EACH_TEST_METHOD)
public class ReservationE2ETest {

    private static final String BASE_URL = "http://localhost:4200";
    private static final String EMAIL = "new.guest@e2e.test";
    // Milisegundos de pausa antes de cada acción para seguir la prueba en pantalla. Cambia este número
    // para hacerla más lenta o más rápida; -De2e.pause=0 la corre a velocidad normal sin esperas fijas.
    private static final long PAUSE_MILLIS = Long.getLong("e2e.pause", 1000);

    private WebDriver driver;
    private WebDriverWait wait;
    private Integer roomTypeId;

    @Autowired
    private TimeService timeService;
    @Autowired
    private ClientRepository clients;
    @Autowired
    private OutgoingMailRepository outgoingMail;
    @Autowired
    private RoomRepository rooms;
    @Autowired
    private RoomTypeRepository roomTypes;

    @BeforeEach
    public void init() {
        WebDriverManager
            .chromedriver()
            .setup();

        ChromeOptions chromeOptions = new ChromeOptions();
        chromeOptions.addArguments("--disable-notifications");
        chromeOptions.addArguments("--disable-extensions");
        chromeOptions.addArguments("--window-size=1440,1000");
        // El CSS de movimiento reducido evita que el scroll suave desplace un botón durante el clic.
        chromeOptions.addArguments("--force-prefers-reduced-motion");
        if (Boolean.getBoolean("e2e.headless")) {
            chromeOptions.addArguments("--headless=new");
        }

        WebDriver chrome = new ChromeDriver(chromeOptions);
        // Con pausa, EventFiringDecorator (de selenium-support) avisa a PauseBeforeActions antes de
        // cada get, click, clear y sendKeys. Sin pausa se usa el ChromeDriver tal cual.
        this.driver = PAUSE_MILLIS > 0
                ? new EventFiringDecorator<>(new PauseBeforeActions()).decorate(chrome)
                : chrome;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(10));
        this.roomTypeId = roomTypes
            .findAllForOptions()
            .get(0)
            .getRoomTypeId();
    }

    @Test
    public void UserCase_registerAndBookOverlappingStays_AssignsDifferentRooms() {
        // 1. Un visitante llega a la landing y abre el formulario de registro.
        driver.get(BASE_URL);
        wait
            .until(ExpectedConditions.elementToBeClickable(By.id("header-login")))
            .click();
        wait
            .until(ExpectedConditions.elementToBeClickable(By.id("client-register-tab")))
            .click();

        wait
            .until(ExpectedConditions.visibilityOfElementLocated(By.id("client-reg-name")))
            .sendKeys("New");
        driver
            .findElement(By.id("client-reg-lastname"))
            .sendKeys("Guest");
        driver
            .findElement(By.id("client-reg-nationalid"))
            .sendKeys("E2E100001");
        driver
            .findElement(By.id("client-reg-phone"))
            .sendKeys("3001234567");
        WebElement email = driver.findElement(By.id("client-reg-email"));
        email.sendKeys("new.guest@invalid");
        driver
            .findElement(By.id("client-reg-password"))
            .sendKeys("Guest2026!");
        driver
            .findElement(By.id("client-register-submit"))
            .click();

        // 2. El correo inválido muestra su mensaje y no crea un cliente.
        String expectedError = "Enter a valid email address, for example name@example.com.";
        wait.until(ExpectedConditions.textToBe(By.id("client-reg-email-error"), expectedError));
        WebElement emailError = driver.findElement(By.id("client-reg-email-error"));
        Assertions
            .assertThat(emailError.getText())
            .isEqualTo(expectedError);
        Assertions
            .assertThat(clients.count())
            .isZero();
        Assertions
            .assertThat(driver.getCurrentUrl())
            .contains("/login");

        // 3. Corrige el formulario y confirma el enlace guardado en la cola aislada.
        // El correo está desactivado para que la prueba no dependa de SMTP ni envíe mensajes.
        email.clear();
        email.sendKeys(EMAIL);
        driver
            .findElement(By.id("client-register-submit"))
            .click();
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("login-password")));
        String mailBody = outgoingMail
            .findAll()
            .stream()
                .filter(mail -> EMAIL.equals(mail.getRecipient()))
                .findFirst()
                .orElseThrow()
                .getBody();
        Matcher confirmationLink = Pattern
            .compile("http://localhost:4200/account-email\\?mode=verify&token=[^\\s]+")
                .matcher(mailBody);
        Assertions
            .assertThat(confirmationLink.find())
            .isTrue();
        driver.get(confirmationLink.group());
        wait
            .until(ExpectedConditions.elementToBeClickable(By.cssSelector("main form button[type='submit']")))
            .click();
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector("main [role='status']")));
        Assertions
            .assertThat(clients.findByEmailIgnoreCase(EMAIL))
            .get()
                .satisfies(client -> Assertions
                    .assertThat(client.isEmailVerified())
                    .isTrue());

        // El acceso tradicional solo permite continuar después de verificar el correo.
        driver.get(BASE_URL + "/login");
        wait
            .until(ExpectedConditions.visibilityOfElementLocated(By.id("login-email")))
            .sendKeys(EMAIL);
        driver
            .findElement(By.id("login-password"))
            .sendKeys("Guest2026!");
        driver
            .findElement(By.cssSelector("form.auth-form button[type='submit']"))
            .click();
        wait.until(ExpectedConditions.urlContains("/profile?auth="));
        wait.until(ExpectedConditions.textToBe(By.id("client-email"), EMAIL));
        Assertions
            .assertThat(driver
            .findElement(By.id("client-email"))
            .getText())
            .isEqualTo(EMAIL);
        Assertions
            .assertThat(clients.findByEmailIgnoreCase(EMAIL))
            .isPresent();
        Assertions
            .assertThat(clients.count())
            .isEqualTo(1);

        // 4. Primera reserva para la semana siguiente, con tres noches de estancia.
        LocalDate firstCheckIn = timeService
            .getCurrentDate()
            .plusDays(7);
        LocalDate firstCheckOut = firstCheckIn.plusDays(3);
        int firstRoomNumber = reserveStay(firstCheckIn, firstCheckOut, 1, 2);
        Assertions
            .assertThat(firstRoomNumber)
            .isIn(901, 902);

        // 5. La segunda estancia cruza la primera. Solo debe quedar la otra habitación.
        LocalDate secondCheckIn = firstCheckIn.plusDays(1);
        LocalDate secondCheckOut = firstCheckOut.plusDays(1);
        List<Room> availableRooms = rooms.findAvailableForBooking(secondCheckIn, secondCheckOut, 1, null);
        Assertions
            .assertThat(availableRooms)
            .hasSize(1);
        Assertions
            .assertThat(availableRooms)
            .extracting(Room::getNumber)
            .doesNotContain(firstRoomNumber);

        int secondRoomNumber = reserveStay(secondCheckIn, secondCheckOut, 2, 1);
        Assertions
            .assertThat(secondRoomNumber)
            .isIn(901, 902)
            .isNotEqualTo(firstRoomNumber);

        // Con ambas reservas persistidas, ninguna de las dos habitaciones está libre en el cruce.
        Assertions
            .assertThat(rooms.findAvailableForBooking(secondCheckIn, firstCheckOut, 1, null))
            .isEmpty();
    }

    /** Repite el mismo recorrido real de reserva; no crea datos mediante repositorios ni llamadas HTTP. */
    private int reserveStay(LocalDate checkIn, LocalDate checkOut, int expectedReservations, int expectedAvailableRooms) {
        wait
            .until(ExpectedConditions.elementToBeClickable(By.id("header-book-now")))
            .click();
        wait
            .until(ExpectedConditions.elementToBeClickable(By.id("atlan-plus-offer-skip")))
            .click();
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("atlan-plus-offer-dialog")));

        wait
            .until(ExpectedConditions.elementToBeClickable(By.id("booking-day-" + checkIn)))
            .click();
        driver
            .findElement(By.id("booking-day-" + checkOut))
            .click();
        driver
            .findElement(By.id("booking-check-availability"))
            .click();

        WebElement availability = wait.until(
                ExpectedConditions.visibilityOfElementLocated(By.id("available-rooms-" + roomTypeId)));
        Assertions
            .assertThat(availability.getDomAttribute("data-available-rooms"))
                .isEqualTo(String.valueOf(expectedAvailableRooms));
        driver
            .findElement(By.id("select-room-type-" + roomTypeId))
            .click();
        wait
            .until(ExpectedConditions.elementToBeClickable(By.id("booking-skip-services")))
            .click();
        wait
            .until(ExpectedConditions.elementToBeClickable(By.id("booking-pay-later")))
            .click();

        wait.until(ExpectedConditions.urlContains("/profile?auth="));
        wait.until(browser -> browser
            .findElements(By.className("booking-card"))
            .size() == expectedReservations);
        List<WebElement> reservations = driver.findElements(By.className("booking-card"));
        Assertions
            .assertThat(reservations.size())
            .isEqualTo(expectedReservations);

        // El historial ordena por llegada descendente: la reserva recién creada aparece primero.
        String detailsId = reservations
            .get(0)
            .getDomAttribute("id")
                .replace("reservation-card-", "reservation-details-");
        wait
            .until(ExpectedConditions.elementToBeClickable(By.id(detailsId)))
            .click();
        WebElement roomNumber = wait.until(
                ExpectedConditions.visibilityOfElementLocated(By.id("reservation-room-number")));
        Assertions
            .assertThat(driver
            .findElement(By.id("reservation-check-in"))
            .getDomAttribute("datetime"))
                .isEqualTo(checkIn.toString());
        Assertions
            .assertThat(driver
            .findElement(By.id("reservation-check-out"))
            .getDomAttribute("datetime"))
                .isEqualTo(checkOut.toString());
        return Integer.parseInt(roomNumber
            .getText()
            .trim());
    }

    @AfterEach
    public void tearDown() {
        if (driver != null) {
            // En modo lento, la última pantalla queda visible antes de cerrar Chrome.
            pause(PAUSE_MILLIS * 3);
            driver.quit();
        }
    }

    private static void pause(long millis) {
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread
                .currentThread()
                .interrupt();
        }
    }

    /**
     * Detiene la prueba PAUSE_MILLIS antes de cada acción del navegador. Las esperas y lecturas no se frenan.
     * Es pública porque EventFiringDecorator invoca estos métodos por reflexión: con private los ignora.
     */
    public static class PauseBeforeActions implements WebDriverListener {
        @Override
        public void beforeGet(WebDriver driver, String url) {
            pause(PAUSE_MILLIS);
        }

        @Override
        public void beforeClick(WebElement element) {
            pause(PAUSE_MILLIS);
        }

        @Override
        public void beforeClear(WebElement element) {
            pause(PAUSE_MILLIS);
        }

        @Override
        public void beforeSendKeys(WebElement element, CharSequence... keysToSend) {
            pause(PAUSE_MILLIS);
        }
    }
}
