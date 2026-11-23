package com.example.demo.service.Integration;

import com.example.demo.dto.request.WompiSubscriptionRequestDTO;
import com.example.demo.entities.Client;
import com.example.demo.entities.Folio;
import com.example.demo.entities.Payment;
import com.example.demo.entities.Subscription;
import com.example.demo.entities.WompiPayment;
import com.example.demo.entities.WompiPayment.Kind;
import com.example.demo.entities.WompiPayment.Status;
import com.example.demo.entities.enums.FolioStatus;
import com.example.demo.entities.enums.NotificationType;
import com.example.demo.entities.enums.PaymentStatus;
import com.example.demo.entities.enums.SubscriptionStatus;
import com.example.demo.service.RoleService;
import com.example.demo.service.SubscriptionService;
import com.example.demo.service.TimeService;
import com.example.demo.service.WompiGateway;
import com.example.demo.service.WompiGateway.Transaction;
import com.example.demo.service.WompiPaymentService;
import com.example.demo.support.HotelFixtures;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

/**
 * I13, I14 e I15. AtlanPlus+ de principio a fin con la pasarela simulada: alta, renovación automática cada
 * 30 días y la gracia de 72 horas después de un cobro rechazado. Los cobros se procesan con el servicio
 * real y confirman sus datos, por eso la base H2 es propia. El reloj del hotel se fija en los límites.
 */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:subscriptiondb;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000",
    "app.mail.enabled=false"
})
@ActiveProfiles("test")
@DirtiesContext
public class SubscriptionLifecycleTest {

    private static final WompiSubscriptionRequestDTO CARD = new WompiSubscriptionRequestDTO("tok_test_card",
            "acceptance-token", "personal-data-token", true);

    @Autowired
    private WompiPaymentService wompi;

    @Autowired
    private SubscriptionService subscriptionService;

    @Autowired
    private RoleService roleService;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private EntityManager entityManager;

    @MockitoSpyBean
    private WompiGateway gateway;

    @MockitoSpyBean
    private TimeService timeService;

    // Clientes cuyo banco rechaza el cobro. Los demás se aprueban.
    private final Set<Integer> declined = ConcurrentHashMap.newKeySet();

    @BeforeEach
    public void setUp() {
        declined.clear();
        // Wompi registra la tarjeta y responde cada cobro con la referencia y el importe que se le enviaron.
        Mockito
            .doReturn(777L)
            .when(gateway)
            .createCardSource(ArgumentMatchers.anyString(), ArgumentMatchers.any());
        Mockito
            .doAnswer(invocation -> {
                WompiPayment payment = invocation.getArgument(0);
                String status = declined.contains(payment.getClientId()) ? "DECLINED" : "APPROVED";
                return new Transaction("tx-" + payment.getReference(), payment.getReference(), status,
                        payment.getAmountInCents(), "COP");
            })
            .when(gateway)
            .createSourceTransaction(ArgumentMatchers.any(), ArgumentMatchers.anyString());
    }

    // ---------- I13. Alta ----------

    @Test
    public void AtlanPlus_subscribe_CreatesThePlanItsPaidReceiptAndRejectsASecondPlan() {
        // arrange
        Client member = saveClient("Alta");
        LocalDate today = timeService.getCurrentDate();

        // act
        wompi.startSubscriptionPayment(member.getClientId(), Kind.SUBSCRIBE, CARD);
        Throwable second = Assertions.catchThrowable(() -> wompi.startSubscriptionPayment(member.getClientId(),
                Kind.SUBSCRIBE, CARD));

        // assert
        // El plan queda al día con el primer vencimiento a 30 días y el medio autorizado para renovar.
        Subscription plan = plan(member);
        Assertions
            .assertThat(plan.getStatus())
            .isEqualTo(SubscriptionStatus.UP_TO_DATE);
        Assertions
            .assertThat(plan.getRenewalDate())
            .isEqualTo(today.plusDays(30));
        Assertions
            .assertThat(plan.getWompiPaymentSourceId())
            .isEqualTo(777L);
        // Un recibo pagado de COP 1.000.000 con un único cobro aprobado.
        List<Folio> receipts = receipts(member);
        Assertions
            .assertThat(receipts)
            .singleElement()
            .satisfies(folio -> {
                Assertions
                    .assertThat(folio.getStatus())
                    .isEqualTo(FolioStatus.PAID);
                Assertions
                    .assertThat(folio.getTotal())
                    .isEqualByComparingTo("1000000");
            });
        Assertions
            .assertThat(payments(receipts.get(0)))
            .extracting(Payment::getStatus)
            .containsExactly(PaymentStatus.APPROVED);
        // Una segunda alta se rechaza antes de pedir otra tarjeta: nada se cobra dos veces.
        Assertions
            .assertThat(second)
            .isInstanceOfSatisfying(ResponseStatusException.class, error -> Assertions
                .assertThat(error.getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT));
        Mockito
            .verify(gateway, Mockito.times(1))
            .createCardSource(ArgumentMatchers.anyString(), ArgumentMatchers.any());
    }

    // ---------- I14. Renovación ----------

    @Test
    public void AtlanPlus_renewalProcessedTwice_ChargesOnceAndMovesTheDueDate() {
        // arrange
        LocalDate due = timeService.getCurrentDate();
        Client member = saveMember("Renueva", due, SubscriptionStatus.UP_TO_DATE);

        // act
        // La medianoche del vencimiento se procesa y, por un reintento, se repite.
        subscriptionService.processSubscription(member.getClientId(), due);
        subscriptionService.processSubscription(member.getClientId(), due);
        WompiPayment renewal = awaitFinal(renewalAttempt(member, due));

        // assert
        Assertions
            .assertThat(attempts(member))
            .hasSize(1);
        Assertions
            .assertThat(renewal.getStatus())
            .isEqualTo(Status.APPROVED);
        Subscription plan = plan(member);
        Assertions
            .assertThat(plan.getRenewalDate())
            .isEqualTo(due.plusDays(30));
        Folio period = folio(member, due);
        Assertions
            .assertThat(period.getStatus())
            .isEqualTo(FolioStatus.PAID);
        Assertions
            .assertThat(payments(period))
            .extracting(Payment::getStatus)
            .containsExactly(PaymentStatus.APPROVED);
    }

    @Test
    public void AtlanPlus_renewalDeclined_LeavesThePlanDelayedWithOneNoticeAndOneEmail() {
        // arrange
        LocalDate due = timeService.getCurrentDate();
        Client member = saveMember("Rechazo", due, SubscriptionStatus.UP_TO_DATE);
        declined.add(member.getClientId());

        // act
        subscriptionService.processSubscription(member.getClientId(), due);
        WompiPayment renewal = awaitFinal(renewalAttempt(member, due));
        // El día sigue procesándose: el plan atrasado espera su gracia sin otro cobro ni otro aviso.
        subscriptionService.processSubscription(member.getClientId(), due);

        // assert
        Assertions
            .assertThat(renewal.getStatus())
            .isEqualTo(Status.DECLINED);
        Subscription plan = plan(member);
        Assertions
            .assertThat(plan.getStatus())
            .isEqualTo(SubscriptionStatus.DELAYED);
        Assertions
            .assertThat(plan.getRenewalDate())
            .isEqualTo(due);
        Assertions
            .assertThat(payments(folio(member, due)))
            .extracting(Payment::getStatus)
            .containsExactly(PaymentStatus.REJECTED);
        Assertions
            .assertThat(attempts(member))
            .hasSize(1);
        Assertions
            .assertThat(notices(member, NotificationType.SUBSCRIPTION_PAYMENT_REJECTED))
            .isEqualTo(1L);
        Assertions
            .assertThat(mails(member))
            .isEqualTo(1L);
    }

    // ---------- I15. Gracia de 72 horas ----------

    @Test
    public void AtlanPlus_paymentAt71Hours59Minutes_SettlesTheSameReceiptAndKeepsTheCycle() {
        // arrange
        // El cobro automático falló a la medianoche del vencimiento. Faltan 60 segundos para las 72 horas.
        LocalDate due = timeService
            .getCurrentDate()
            .minusDays(2);
        Client member = saveMember("Gracia", due, SubscriptionStatus.DELAYED);
        Integer planId = plan(member).getSubscriptionId();
        Folio period = transactions.execute(status -> {
            HotelFixtures fixtures = new HotelFixtures(entityManager, roleService, null);
            Folio folio = fixtures.subscriptionFolio(entityManager.find(Client.class, member.getClientId()),
                    entityManager.find(Subscription.class, planId), due, FolioStatus.PENDING);
            fixtures.payment(folio, "1000000.00", "WOMPI", PaymentStatus.REJECTED, due.atStartOfDay());
            return folio;
        });
        fixClock(due
            .plusDays(2)
            .atTime(23, 59));

        // act
        wompi.startSubscriptionPayment(member.getClientId(), Kind.SETTLE, CARD);

        // assert
        // El pago se suma al mismo recibo: conserva su fecha de facturación y el ciclo sigue desde el vencimiento.
        Subscription plan = plan(member);
        Assertions
            .assertThat(plan.getStatus())
            .isEqualTo(SubscriptionStatus.UP_TO_DATE);
        Assertions
            .assertThat(plan.getRenewalDate())
            .isEqualTo(due.plusDays(30));
        Folio settled = transactions.execute(status -> entityManager.find(Folio.class, period.getFolioId()));
        Assertions
            .assertThat(settled.getBillingDate())
            .isEqualTo(due);
        Assertions
            .assertThat(settled.getStatus())
            .isEqualTo(FolioStatus.PAID);
        Assertions
            .assertThat(payments(settled))
            .extracting(Payment::getStatus)
            .containsExactly(PaymentStatus.REJECTED, PaymentStatus.APPROVED);
        Assertions
            .assertThat(receipts(member))
            .hasSize(1);
    }

    @Test
    public void AtlanPlus_after72Hours_ThePlanExpiresKeepingItsReceiptsAndWarnsOnce() {
        // arrange
        LocalDate due = timeService
            .getCurrentDate()
            .minusDays(3);
        Client member = saveMember("Vence", due, SubscriptionStatus.DELAYED);
        Integer planId = plan(member).getSubscriptionId();
        transactions.executeWithoutResult(status -> {
            HotelFixtures fixtures = new HotelFixtures(entityManager, roleService, null);
            Folio folio = fixtures.subscriptionFolio(entityManager.find(Client.class, member.getClientId()),
                    entityManager.find(Subscription.class, planId), due, FolioStatus.PENDING);
            fixtures.payment(folio, "1000000.00", "WOMPI", PaymentStatus.REJECTED, due.atStartOfDay());
        });
        // Exactamente 72 horas después de la medianoche del vencimiento.
        fixClock(due
            .plusDays(3)
            .atStartOfDay());

        // act
        Throwable latePayment = Assertions.catchThrowable(() -> wompi.startSubscriptionPayment(member.getClientId(),
                Kind.SETTLE, CARD));
        subscriptionService.processSubscription(member.getClientId(), due.plusDays(3));
        subscriptionService.processSubscription(member.getClientId(), due.plusDays(3));
        subscriptionService.processSubscription(member.getClientId(), due.plusDays(4));

        // assert
        // A las 72 horas ya no se acepta el pago: el plan desaparece una sola vez y el historial se conserva.
        Assertions
            .assertThat(latePayment)
            .isInstanceOfSatisfying(ResponseStatusException.class, error -> Assertions
                .assertThat(error.getReason())
                .contains("72-hour"));
        Long plans = transactions.execute(status -> entityManager
            .createQuery("SELECT COUNT(s) FROM Subscription s WHERE s.client.clientId = :id", Long.class)
            .setParameter("id", member.getClientId())
            .getSingleResult());
        Assertions
            .assertThat(plans)
            .isZero();
        Assertions
            .assertThat(receipts(member))
            .singleElement()
            .satisfies(folio -> Assertions
                .assertThat(payments(folio))
                .hasSize(1));
        Assertions
            .assertThat(notices(member, NotificationType.SUBSCRIPTION_EXPIRED))
            .isEqualTo(1L);
        Assertions
            .assertThat(mails(member))
            .isEqualTo(1L);
        Mockito
            .verify(gateway, Mockito.never())
            .createSourceTransaction(ArgumentMatchers.any(), ArgumentMatchers.anyString());
    }

    // ---------- Utilidades ----------

    private Client saveClient(String name) {
        return transactions.execute(status -> new HotelFixtures(entityManager, roleService, null).client(name));
    }

    /** Cliente con un plan en el estado indicado, con medio de pago autorizado y vencimiento en esa fecha. */
    private Client saveMember(String name, LocalDate renewalDate, SubscriptionStatus planStatus) {
        return transactions.execute(status -> {
            HotelFixtures fixtures = new HotelFixtures(entityManager, roleService, null);
            Client client = fixtures.client(name);
            fixtures.subscription(client, renewalDate, planStatus);
            return client;
        });
    }

    private void fixClock(java.time.LocalDateTime now) {
        Mockito
            .doReturn(now)
            .when(timeService)
            .getCurrentDateTime();
    }

    private Subscription plan(Client client) {
        return transactions.execute(status -> entityManager
            .createQuery("SELECT s FROM Subscription s WHERE s.client.clientId = :id", Subscription.class)
            .setParameter("id", client.getClientId())
            .getSingleResult());
    }

    private List<Folio> receipts(Client client) {
        return transactions.execute(status -> entityManager
            .createQuery("SELECT f FROM Folio f WHERE f.billingClientId = :id", Folio.class)
            .setParameter("id", client.getClientId())
            .getResultList());
    }

    private Folio folio(Client client, LocalDate billingDate) {
        return transactions.execute(status -> entityManager
            .createQuery("SELECT f FROM Folio f WHERE f.billingClientId = :id AND f.billingDate = :day", Folio.class)
            .setParameter("id", client.getClientId())
            .setParameter("day", billingDate)
            .getSingleResult());
    }

    private List<Payment> payments(Folio folio) {
        return transactions.execute(status -> entityManager
            .createQuery("SELECT p FROM Payment p WHERE p.folio.folioId = :id ORDER BY p.paymentId", Payment.class)
            .setParameter("id", folio.getFolioId())
            .getResultList());
    }

    private List<WompiPayment> attempts(Client client) {
        return transactions.execute(status -> entityManager
            .createQuery("SELECT p FROM WompiPayment p WHERE p.clientId = :id AND p.kind = :kind", WompiPayment.class)
            .setParameter("id", client.getClientId())
            .setParameter("kind", Kind.RENEW)
            .getResultList());
    }

    private String renewalAttempt(Client client, LocalDate due) {
        return "renew-" + plan(client).getSubscriptionId() + "-" + due;
    }

    /** El cobro de renovación queda en cola: se procesa hasta su resultado (aprobado o rechazado). */
    private WompiPayment awaitFinal(String reference) {
        long deadline = System.currentTimeMillis() + 20_000;
        WompiPayment current = transactions.execute(status -> entityManager.find(WompiPayment.class, reference));
        while ((current.getStatus() == Status.QUEUED || current.getStatus() == Status.PENDING)
                && System.currentTimeMillis() < deadline) {
            wompi.processWompiPayments();
            try {
                Thread.sleep(200);
            } catch (InterruptedException interrupted) {
                Thread
                    .currentThread()
                    .interrupt();
                break;
            }
            current = transactions.execute(status -> entityManager.find(WompiPayment.class, reference));
        }
        return current;
    }

    private Long notices(Client client, NotificationType type) {
        return transactions.execute(status -> entityManager
            .createQuery("SELECT COUNT(n) FROM Notification n WHERE n.user.id = :id AND n.type = :type", Long.class)
            .setParameter("id", client
                .getUser()
                .getId())
            .setParameter("type", type)
            .getSingleResult());
    }

    private Long mails(Client client) {
        return transactions.execute(status -> entityManager
            .createQuery("SELECT COUNT(m) FROM OutgoingMail m WHERE m.recipient = :email", Long.class)
            .setParameter("email", client.getEmail())
            .getSingleResult());
    }
}
