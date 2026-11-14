package com.example.demo.e2e;

import static com.example.demo.e2e.ReservationCheckoutDataLoader.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.dto.response.ReservationDTO;
import com.example.demo.dto.response.ReservationDetailDTO;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.entities.enums.RoomStatus;
import com.example.demo.repository.OperatorRepository;
import com.example.demo.repository.RoomRepository;
import com.example.demo.repository.ServiceRepository;
import com.example.demo.service.TimeService;
import com.example.demo.service.interfaces.ReservationService;
import io.github.bonigarcia.wdm.WebDriverManager;
import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.ElementClickInterceptedException;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.WindowType;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.events.EventFiringDecorator;
import org.openqa.selenium.support.events.WebDriverListener;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

/**
 * Segunda E2E: cliente y operador en dos pestañas, check-in, dos servicios, cobro y check-out.
 * Primero iniciar Angular en http://localhost:4200. Dejar libre 8080: Spring inicia el backend de pruebas.
 * Windows, desde Springboot-Backend: .\mvnw.cmd "-Dtest=ReservationCheckoutE2ETest" test
 * Linux: ./mvnw -Dtest=ReservationCheckoutE2ETest test
 * Opcionales: -De2e.pause=0 para velocidad normal y -De2e.headless=true para ejecutar sin ventana.
 * Resultados: target/surefire-reports/com.example.demo.e2e.ReservationCheckoutE2ETest.txt
 */
@SpringBootTest(webEnvironment = SpringBootTest
    .WebEnvironment
    .DEFINED_PORT, properties = {
        "server.port=8080",
        "spring.datasource.url=jdbc:h2:mem:checkout_e2edb;DB_CLOSE_DELAY=-1"
})
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext
    .ClassMode
    .BEFORE_EACH_TEST_METHOD)
@Import(ReservationCheckoutDataLoader.class)
public class ReservationCheckoutE2ETest {
    private static final String BASE_URL = "http://localhost:4200";
    // Se conserva el modo lento del primer caso para seguir los pasos en pantalla.
    private static final long PAUSE_MILLIS = Long.getLong("e2e.pause", 1000);
    private static final BigDecimal SERVICES_TOTAL = LAUNDRY_PRICE.add(MINIBAR_PRICE);
    private static final BigDecimal FINAL_TOTAL = STAY_TOTAL.add(SERVICES_TOTAL);
    private WebDriver driver;
    private WebDriverWait wait;
    private ReservationDTO original;
    private Integer operatorId;

    // Estas dependencias reales permiten comprobar lo persistido; no sustituyen las acciones de la UI.
    @Autowired private ReservationService reservations;
    @Autowired private OperatorRepository operators;
    @Autowired private ServiceRepository services;
    @Autowired private RoomRepository rooms;
    @Autowired private TimeService time;

    @BeforeEach
    public void init() {
        WebDriverManager
            .chromedriver()
            .setup();
        ChromeOptions options = new ChromeOptions();
        options.addArguments("--disable-notifications", "--disable-extensions", "--window-size=1440,1000",
                "--force-prefers-reduced-motion");
        if (Boolean.getBoolean("e2e.headless")) options.addArguments("--headless=new");
        WebDriver chrome = new ChromeDriver(options);
        driver = PAUSE_MILLIS > 0
                ? new EventFiringDecorator<>(new PauseBeforeActions()).decorate(chrome) : chrome;
        wait = new WebDriverWait(driver, Duration.ofSeconds(10));
        // Los identificadores se consultan, sin suponer qué números autogeneró H2.
        original = reservations
            .listReservations()
            .stream()
                .filter(reservation -> RESERVATION_CODE.equals(reservation.getReservationCode()))
                .findFirst()
            .orElseThrow();
        operatorId = operators
            .findByEmailIgnoreCase(OPERATOR_EMAIL)
            .orElseThrow()
            .getOperatorId();
    }

    @Test
    // Cierra el contexto y libera 8080 al terminar, también si una comprobación falla.
    @DirtiesContext(methodMode = DirtiesContext
        .MethodMode
        .AFTER_METHOD)
    public void UserCase_existingGuestAndOperator_CheckInAddTwoServicesPayAndCheckOut() {
        int id = original.getReservationId();
        String clientTab = driver.getWindowHandle();

        // 1. El cliente existente ingresa y encuentra la reserva que hizo catorce días atrás.
        driver.get(BASE_URL);
        click("header-login");
        write(
            "login-email",
            CLIENT_EMAIL
        );
        write(
            "login-password",
            CLIENT_PASSWORD
        );
        click("login-submit");
        wait.until(ExpectedConditions.urlContains("/profile?auth="));
        assertThat(visible("client-email").getText()).isEqualTo(CLIENT_EMAIL);
        click("reservation-filter-CONFIRMED");
        assertThat(visible("reservation-card-" + id).getText()).contains(RESERVATION_CODE);
        assertThat(visible("reservation-card-status-" + id).getText()).isEqualTo("Confirmed");
        assertThat(original
            .getCreatedAt()
            .toLocalDate()).isBefore(original.getCheckInDate());
        click("reservation-details-" + id);
        expectMoney(
            "reservation-total",
            STAY_TOTAL
        );
        expectMoney(
            "reservation-balance",
            BigDecimal.ZERO
        );

        // 2. El operador entra en otra pestaña, abre Reservations y revisa la reserva del cliente.
        driver
            .switchTo()
            .newWindow(WindowType.TAB);
        String operatorTab = driver.getWindowHandle();
        assertThat(driver.getWindowHandles()).hasSize(2);
        driver.get(BASE_URL);
        click("header-login");
        write(
            "login-email",
            OPERATOR_EMAIL
        );
        write(
            "login-password",
            OPERATOR_PASSWORD
        );
        click("login-submit");
        wait.until(ExpectedConditions.urlToBe(BASE_URL + "/operator/" + operatorId));
        click("staff-reservations");
        click("staff-reservation-detail-" + id);
        assertThat(visible("reservation-title").getText()).isEqualTo("Confirmed");
        // El botón de check-in de esta aplicación está en el tablero de recepción.
        click("staff-home");
        click("check-in-" + id);
        visible("desk-in-house-" + id);
        assertThat(reservations
            .findDetail(id)
            .getStatus()).isEqualTo(ReservationStatus.CHECKED_IN);

        // La pestaña del cliente también debe mostrar la estancia en curso al actualizar el perfil.
        driver
            .switchTo()
            .window(clientTab);
        click("header-profile");
        click("reservation-filter-CHECKED_IN");
        assertThat(visible("reservation-card-status-" + id).getText()).isEqualTo("Checked In");

        // 3. Añade lavandería y minibar desde el formulario, comprobando el incremento de $50.000.
        driver
            .switchTo()
            .window(operatorTab);
        click("staff-reservations");
        click("staff-reservation-detail-" + id);
        click("reservation-edit");
        int laundryId = services
            .findByUrlNameIgnoreCase("checkout-laundry")
            .orElseThrow()
            .getServiceId();
        int minibarId = services
            .findByUrlNameIgnoreCase("checkout-minibar")
            .orElseThrow()
            .getServiceId();
        click("reservation-service-option-" + laundryId);
        click("reservation-service-option-" + minibarId);
        expectMoney(
            "reservation-preview-total",
            FINAL_TOTAL
        );
        click("reservation-save");
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("reservation-save")));
        expectMoney(
            "reservation-total",
            FINAL_TOTAL
        );
        expectMoney(
            "reservation-paid",
            STAY_TOTAL
        );
        expectMoney(
            "reservation-balance",
            SERVICES_TOTAL
        );

        // Las lecturas adicionales confirman que la UI guardó dos cargos de una unidad y ningún cobro extra.
        ReservationDetailDTO withServices = reservations.readReservationDetails(id);
        assertThat(withServices.charges()).hasSize(2);
        assertThat(withServices.charges())
            .extracting(ReservationDetailDTO.ChargeDTO::concept)
                .containsExactlyInAnyOrder(
                    "Laundry Service",
                    "In-room Minibar"
                );
        assertThat(withServices.charges())
            .extracting(ReservationDetailDTO.ChargeDTO::unitPrice)
                .usingElementComparator(BigDecimal::compareTo)
            .containsExactlyInAnyOrder(
                    LAUNDRY_PRICE,
                    MINIBAR_PRICE
                );
        assertThat(withServices.charges()).allSatisfy(charge -> assertThat(charge.quantity()).isEqualTo(1));
        assertThat(withServices.payments()).hasSize(1);
        assertThat(withServices.balance()).isEqualByComparingTo(SERVICES_TOTAL);
        driver
            .switchTo()
            .window(clientTab);
        click("reservation-details-" + id);
        expectMoney(
            "reservation-total",
            FINAL_TOTAL
        );
        expectMoney(
            "reservation-balance",
            SERVICES_TOTAL
        );

        // 4. Se simula exclusivamente el tiempo de la estancia. El coordinador procesa las medianoches.
        // Ningún servicio de Java hace check-in, contrata servicios, paga o hace check-out por el navegador.
        time.advanceTo(original
            .getCheckOutDate()
            .atTime(
            12,
            0
        ));
        wait.until(browser -> !time
            .state()
            .advancing());
        assertThat(time
            .state()
            .error()).isNull();
        assertThat(time.getCurrentDate()).isEqualTo(original.getCheckOutDate());
        driver
            .switchTo()
            .window(operatorTab);
        click("staff-home");
        visible("desk-departure-" + id);
        // Antes del pago hay una acción para cobrar, pero todavía no se permite finalizar la reserva.
        assertThat(driver.findElements(By.id("check-out-" + id))).isEmpty();
        click("collect-balance-" + id);
        expectMoney(
            "reservation-balance",
            SERVICES_TOTAL
        );
        click("cash-payment-toggle");
        WebElement amount = visible("cash-amount");
        assertThat(new BigDecimal(amount.getDomProperty("value"))).isEqualByComparingTo(SERVICES_TOTAL);
        assertThat(new BigDecimal(amount.getDomAttribute("max"))).isEqualByComparingTo(SERVICES_TOTAL);
        write(
            "cash-amount",
            SERVICES_TOTAL.toPlainString()
        );
        click("cash-payment-submit");
        expectMoney(
            "reservation-balance",
            BigDecimal.ZERO
        );
        expectMoney(
            "reservation-total",
            FINAL_TOTAL
        );
        expectMoney(
            "reservation-paid",
            FINAL_TOTAL
        );
        assertThat(visible("reservation-folio-status").getText()).isEqualTo("Paid");

        // El historial conserva el alojamiento y añade exactamente un cobro aprobado de los dos servicios.
        ReservationDetailDTO paid = reservations.readReservationDetails(id);
        assertThat(paid.payments()).hasSize(2);
        ReservationDetailDTO.PaymentViewDTO cash = paid
            .payments()
            .stream()
                .filter(payment -> "CASH".equals(payment.paymentMethod()))
            .findFirst()
            .orElseThrow();
        assertThat(cash.amount()).isEqualByComparingTo(SERVICES_TOTAL);
        assertThat(cash.status()).isEqualTo("APPROVED");
        assertThat(cash.operatorName()).isEqualTo("Operator Checkout");
        assertThat(visible("reservation-payments").findElements(By.className("record"))).hasSize(2);
        WebElement receipt = visible("reservation-payment-" + cash.paymentId());
        assertThat(receipt.getText()).contains(
            "Approved",
            "Cash",
            "Operator Checkout"
        );
        assertThat(money(receipt
            .findElement(By.tagName("strong"))
            .getText())).isEqualByComparingTo(SERVICES_TOTAL);

        // 5. Con la cuenta saldada, el operador hace check-out y la habitación queda en limpieza.
        click("staff-home");
        click("check-out-" + id);
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("desk-departure-" + id)));
        assertThat(reservations
            .findDetail(id)
            .getStatus()).isEqualTo(ReservationStatus.CHECKED_OUT);
        assertThat(rooms
            .findAll()
            .stream()
            .filter(room -> room
            .getNumber()
            .equals(903))
            .findFirst()
                .orElseThrow()
            .getStatus()).isEqualTo(RoomStatus.CLEANING);

        // El cliente ve la reserva finalizada en su historial y confirma que ya no debe dinero.
        driver
            .switchTo()
            .window(clientTab);
        click("header-profile");
        click("reservation-filter-CHECKED_OUT");
        assertThat(visible("reservation-card-status-" + id).getText()).isEqualTo("Checked Out");
        click("reservation-details-" + id);
        assertThat(visible("reservation-title").getText()).isEqualTo("Checked Out");
        expectMoney(
            "reservation-balance",
            BigDecimal.ZERO
        );
        expectMoney(
            "reservation-total",
            FINAL_TOTAL
        );
        assertThat(reservations
            .readReservationDetails(id)
            .payments()).hasSize(2);
    }

    /** Espera elementos visibles mediante IDs estables; no usa XPath ni selectores por posición. */
    private WebElement visible(String id) {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(By.id(id)));
    }

    /**
     * Centra el control antes del clic para que la barra fija no lo tape después de revisar un saldo.
     * JavaScript solo desplaza la página y consulta qué elemento recibe el clic: nunca pulsa el botón.
     * El clic sigue siendo nativo de Selenium; una superposición persistente hace fallar la espera.
     */
    private void click(String id) {
        new WebDriverWait(driver, Duration.ofSeconds(10))
                .withMessage("El control " + id + " debe estar visible y libre de superposiciones.")
                .until(browser -> {
                    try {
                        WebElement element = ExpectedConditions
                            .elementToBeClickable(By.id(id))
                            .apply(browser);
                        if (element == null) return false;
                        JavascriptExecutor scripts = (JavascriptExecutor) browser;
                        scripts.executeScript(
                                "arguments[0].scrollIntoView({block:'center', inline:'center', behavior:'instant'});",
                                element);
                        // Se comprueba el centro real, el mismo punto que utiliza WebElement.click().
                        Object uncovered = scripts.executeScript("""
                                const element = arguments[0];
                                const rect = element.getBoundingClientRect();
                                const hit = document.elementFromPoint(
                                    rect.left + rect.width / 2, rect.top + rect.height / 2);
                                return hit !== null && (hit === element || element.contains(hit));
                                """, element);
                        if (!Boolean
                            .TRUE
                            .equals(uncovered)) return false;
                        element.click();
                        return true;
                    } catch (ElementClickInterceptedException | StaleElementReferenceException changed) {
                        // Angular o el desplazamiento pueden cambiar el elemento entre comprobarlo y pulsarlo.
                        return false;
                    }
                });
    }

    /** Limpia y escribe en un control visible, reproduciendo las acciones del usuario. */
    private void write(String id, String value) {
        WebElement input = visible(id);
        input.clear();
        input.sendKeys(value);
    }

    /** Convierte el importe inglés mostrado, como COP50,000, a un decimal para comparar valores. */
    private BigDecimal money(String text) {
        return new BigDecimal(text.replaceAll("[^0-9.-]", ""));
    }

    /** Espera el importe exacto para evitar leer un saldo anterior mientras Angular recibe la respuesta. */
    private void expectMoney(String id, BigDecimal expected) {
        visible(id);
        wait.until(browser -> money(browser
            .findElement(By.id(id))
            .getText()).compareTo(expected) == 0);
        assertThat(money(driver
            .findElement(By.id(id))
            .getText())).isEqualByComparingTo(expected);
    }

    @AfterEach
    public void tearDown() {
        if (driver != null) {
            // Igual que en el primer caso, deja la pantalla visible y después cierra ambas pestañas.
            pause(PAUSE_MILLIS * 3);
            driver.quit();
        }
    }

    /** Pausa visual opcional; las esperas de sincronización dependen siempre de WebDriverWait. */
    private static void pause(long millis) {
        if (millis <= 0) return;
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread
                .currentThread()
                .interrupt();
        }
    }

    /** Es pública para que el decorador pueda invocarla por reflexión, como en la primera E2E. */
    public static class PauseBeforeActions implements WebDriverListener {
        @Override public void beforeGet(WebDriver browser, String url) { pause(PAUSE_MILLIS); }
        @Override public void beforeClick(WebElement element) { pause(PAUSE_MILLIS); }
        @Override public void beforeClear(WebElement element) { pause(PAUSE_MILLIS); }
        @Override public void beforeSendKeys(WebElement element, CharSequence... keys) { pause(PAUSE_MILLIS); }
    }
}
