package com.example.demo.service;

import com.example.demo.dto.response.SubscriptionDetailDTO;
import com.example.demo.dto.response.SubscriptionReceiptDTO;
import com.example.demo.entities.Client;
import com.example.demo.entities.Folio;
import com.example.demo.entities.Payment;
import com.example.demo.entities.Subscription;
import com.example.demo.entities.WompiPayment;
import com.example.demo.entities.WompiPayment.Kind;
import com.example.demo.entities.WompiPayment.Status;
import com.example.demo.entities.enums.FolioStatus;
import com.example.demo.entities.enums.FolioConcept;
import com.example.demo.entities.enums.PaymentStatus;
import com.example.demo.entities.enums.SubscriptionStatus;
import com.example.demo.repository.ClientRepository;
import com.example.demo.repository.FolioRepository;
import com.example.demo.repository.PaymentRepository;
import com.example.demo.repository.SubscriptionRepository;
import com.example.demo.repository.WompiPaymentRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Afiliación, cobro periódico y baja. Del medio autorizado solo conserva su identificador externo. */
@Service
// Spring envuelve las llamadas externas al servicio en una transacción y revierte sus cambios si falla la operación.
@Transactional
public class SubscriptionService {
    public static final BigDecimal PRICE = new BigDecimal("1000000.00");
    private final SubscriptionRepository subscriptions;
    private final ClientRepository clients;
    private final FolioRepository folios;
    private final PaymentRepository payments;
    private final TimeService time;
    private final SubscriptionPaymentNoticeService paymentNotice;
    private final WompiPaymentRepository wompiPayments;
    // Los avisos dentro de la web se confirman junto con el cambio del plan, igual que el correo.
    private final SubscriptionNotificationService notifications;

    public SubscriptionService(SubscriptionRepository subscriptions, ClientRepository clients,
            FolioRepository folios, PaymentRepository payments, TimeService time,
            SubscriptionPaymentNoticeService paymentNotice,
            WompiPaymentRepository wompiPayments,
            SubscriptionNotificationService notifications
    ) {
        this.subscriptions = subscriptions;
        this.clients = clients;
        this.folios = folios;
        this.payments = payments;
        this.time = time;
        this.paymentNotice = paymentNotice;
        this.wompiPayments = wompiPayments;
        this.notifications = notifications;
    }

    /** Distingue un cliente inexistente de uno válido sin plan, cuyo resultado es null. */
    @Transactional(readOnly = true)
    public SubscriptionDetailDTO readSubscription(Integer clientId) {
        if (!clients.existsById(clientId)) {
            throw missingClient();
        }
        return subscriptions
            .findByClient_ClientId(clientId)
            .map(row -> SubscriptionDetailDTO.fromSubscription(
            row,
            PRICE
        ))
            .orElse(null);
    }

    private SubscriptionDetailDTO activateSubscription(
        Client client,
        Long sourceId
    ) {
        LocalDateTime now = time.getCurrentDateTime();
        // Primero existen el folio y su pago aprobado. Solo entonces se crea y enlaza la afiliación.
        Folio folio = newFolio(
            client,
            null,
            now.toLocalDate(),
            now
        );
        savePayment(
            folio,
            now,
            true,
            "WOMPI"
        );
        folio.setStatus(FolioStatus.PAID);
        Subscription subscription = subscriptions.save(Subscription
            .builder()
                .client(client)
                .renewalDate(now
                    .toLocalDate()
                    .plusDays(30))
                .status(SubscriptionStatus.UP_TO_DATE)
                .wompiPaymentSourceId(sourceId)
                .build());
        folio.setSubscription(subscription);
        notifications.started(client, subscription);
        return SubscriptionDetailDTO.fromSubscription(
            subscription,
            PRICE
        );
    }

    /** Solo se permite la cancelación voluntaria al día. Los movimientos históricos se conservan. */
    public void cancelSubscription(Integer clientId) {
        Client client = lockClient(clientId);
        Subscription subscription = lockSubscription(clientId);
        if (subscription.getStatus() != SubscriptionStatus.UP_TO_DATE) {
            throw conflict("A delayed subscription can be paid or will expire automatically after 72 hours.");
        }
        removeSubscription(subscription);
        notifications.cancelled(client);
    }

    // La regularización conserva el vencimiento original para calcular el ciclo siguiente.
    private SubscriptionDetailDTO settlePaidSubscription(
        Client client,
        Subscription subscription,
        Long sourceId
    ) {
        LocalDateTime now = time.getCurrentDateTime();
        LocalDate due = subscription.getRenewalDate();
        Folio folio = folios
            .findBySubscription_SubscriptionIdAndBillingDate(
            subscription.getSubscriptionId(),
            due
        )
            .orElseThrow();
        savePayment(
            folio,
            now,
            true,
            "WOMPI"
        );
        subscription.setWompiPaymentSourceId(sourceId);
        folio.setStatus(FolioStatus.PAID);
        subscription.setStatus(SubscriptionStatus.UP_TO_DATE);
        subscription.setRenewalDate(subscription
            .getRenewalDate()
            .plusDays(30));
        notifications.renewed(client, subscription);
        return SubscriptionDetailDTO.fromSubscription(
            subscription,
            PRICE
        );
    }

    /** Una transacción por cliente y día. Repetir el procesamiento no cobra el mismo vencimiento dos veces. */
    public void processSubscription(Integer clientId, LocalDate day) {
        // Todas las operaciones adquieren primero el cliente y después su plan para mantener el mismo orden de bloqueo.
        Client client = clients
            .lockForSubscription(clientId)
            .orElse(null);
        if (client == null) {
            return;
        }
        Subscription subscription = subscriptions
            .lockByClientId(clientId)
            .orElse(null);
        if (subscription == null || subscription
            .getRenewalDate()
            .isAfter(day)) {
            return;
        }
        if (subscription.getStatus() == SubscriptionStatus.DELAYED) {
            // El intento fallido ocurre a medianoche. Tres fechas después se cumplen las 72 horas de gracia.
            if (!day.isBefore(subscription
                .getRenewalDate()
                .plusDays(3))) {
                removeSubscription(subscription);
                // La baja y el aviso se confirman juntos. Un reintento no encuentra el plan eliminado.
                paymentNotice.enqueueExpiredSubscription(client);
                notifications.expired(client);
            }
            return;
        }
        LocalDate due = subscription.getRenewalDate();
        if (subscription.getWompiPaymentSourceId() == null) {
            // La ausencia de medio autorizado se registra como un cobro fallido y activa el aviso habitual.
            applyRenewal(
                client,
                subscription,
                false
            );
            return;
        }
        if (wompiPayments.existsBySubscriptionIdAndRenewalDateAndKind(
            subscription.getSubscriptionId(),
            due,
            Kind.RENEW
        )) {
            return;
        }
        // Se confirma una referencia única antes del primer POST externo. El procesador la reutiliza ante reintentos.
        WompiPayment attempt = WompiPayment
            .builder()
            .reference("renew-" + subscription.getSubscriptionId() + "-" + due)
            .kind(Kind.RENEW)
            .status(Status.QUEUED)
            .clientId(clientId)
            .subscriptionId(subscription.getSubscriptionId())
            .renewalDate(due)
            .paymentSourceId(subscription.getWompiPaymentSourceId())
            .amountInCents(WompiGateway.cents(PRICE))
            .nextCheckAt(Instant.now())
            .build();
        wompiPayments.save(attempt);
    }

    /** Conserva el primer pago separado de la regularización del vencimiento actual. */
    public Subscription prepareWompiSubscription(
        Integer clientId,
        Kind kind
    ) {
        lockClient(clientId);
        if (kind == Kind.SUBSCRIBE) {
            if (subscriptions.existsByClient_ClientId(clientId)) {
                throw conflict("This client already has an AtlanPlus+ subscription.");
            }
            return null;
        }
        Subscription subscription = lockSubscription(clientId);
        if (subscription.getStatus() != SubscriptionStatus.DELAYED) {
            throw conflict("This subscription has no delayed payment.");
        }
        if (!time.getCurrentDate().isBefore(subscription.getRenewalDate().plusDays(3))) {
            throw conflict("The 72-hour payment period has expired.");
        }
        return subscription;
    }

    /** Verifica que el plan y su ciclo sigan siendo los mismos después de un cobro asíncrono. */
    public boolean applyWompiSubscription(
        WompiPayment payment,
        boolean approved
    ) {
        Client client = clients.lockForSubscription(payment.getClientId()).orElse(null);
        if (client == null) {
            return false;
        }
        Subscription subscription = subscriptions.lockByClientId(payment.getClientId()).orElse(null);
        if (payment.getKind() == Kind.SUBSCRIBE) {
            if (subscription != null || !approved) {
                return false;
            }
            activateSubscription(
                client,
                payment.getPaymentSourceId()
            );
            return true;
        }
        if (subscription == null || !subscription.getSubscriptionId().equals(payment.getSubscriptionId())
                || !subscription.getRenewalDate().equals(payment.getRenewalDate())) {
            return false;
        }
        if (payment.getKind() == Kind.SETTLE) {
            if (!approved || subscription.getStatus() != SubscriptionStatus.DELAYED
                    || !time.getCurrentDate().isBefore(subscription.getRenewalDate().plusDays(3))) {
                return false;
            }
            settlePaidSubscription(
                client,
                subscription,
                payment.getPaymentSourceId()
            );
            return true;
        }
        if (subscription.getStatus() != SubscriptionStatus.UP_TO_DATE) {
            return false;
        }
        applyRenewal(
            client,
            subscription,
            approved
        );
        return true;
    }

    private void applyRenewal(
        Client client,
        Subscription subscription,
        boolean approved
    ) {
        LocalDate due = subscription.getRenewalDate();
        Folio folio = folios
            .findBySubscription_SubscriptionIdAndBillingDate(subscription.getSubscriptionId(), due)
            .orElseGet(() -> newFolio(client, subscription, due, due.atStartOfDay()));
        if (!payments.findByFolio_FolioIdOrderByPaidAtAsc(folio.getFolioId()).isEmpty()) {
            return;
        }
        savePayment(
            folio,
            due.atStartOfDay(),
            approved,
            "WOMPI"
        );
        folio.setStatus(approved ? FolioStatus.PAID : FolioStatus.PENDING);
        if (approved) {
            subscription.setRenewalDate(due.plusDays(30));
            notifications.renewed(client, subscription);
        } else {
            subscription.setStatus(SubscriptionStatus.DELAYED);
            paymentNotice.enqueueRejectedPayment(
                client,
                due,
                PRICE
            );
            notifications.paymentRejected(client, due);
        }
    }

    /** La baja de una cuenta retira su afiliación sin borrar los pagos que alimentan contabilidad. */
    public void removeForDeletedClient(Integer clientId) {
        lockClient(clientId);
        subscriptions
            .lockByClientId(clientId)
            .ifPresent(this::removeSubscription);
    }

    /** El identificador histórico del cliente permite consultar recibos de planes eliminados. */
    @Transactional(readOnly = true)
    public List<SubscriptionReceiptDTO> history(Integer clientId) {
        List<SubscriptionReceiptDTO> history = new ArrayList<>();
        for (Folio folio : folios.findByBillingClientIdOrderByIssuedAtDesc(clientId)) {
            List<Payment> folioPayments = payments.findByFolio_FolioIdOrderByPaidAtAsc(folio.getFolioId());
            history.add(SubscriptionReceiptDTO.fromFolio(
                folio,
                folioPayments
            ));
        }
        return history;
    }

    private Client lockClient(Integer id) {
        return clients
            .lockForSubscription(id)
            .orElseThrow(this::missingClient);
    }

    private Subscription lockSubscription(Integer id) {
        return subscriptions
            .lockByClientId(id)
            .orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "AtlanPlus+ subscription not found."));
    }

    /** La afiliación inicial enlaza la suscripción después del pago. En renovaciones ya existe esa relación. */
    private Folio newFolio(Client client, Subscription subscription, LocalDate billingDate, LocalDateTime issuedAt) {
        return folios.save(Folio
            .builder()
                .subscription(subscription)
                .billingClientId(client.getClientId())
                .concept(FolioConcept.SUBSCRIPTION)
                .billingDate(billingDate)
                .total(PRICE)
                .issuedAt(issuedAt)
                .status(FolioStatus.PENDING)
                .build());
    }

    private void savePayment(Folio folio, LocalDateTime paidAt, boolean approved, String method) {
        payments.save(Payment
            .builder()
                .folio(folio)
                .amount(PRICE)
                .paymentMethod(method)
                .paidAt(paidAt)
                .status(approved ? PaymentStatus.APPROVED : PaymentStatus.REJECTED)
                .build());
    }

    /** Desvincula primero la clave foránea. El concepto, cliente, total y pagos quedan intactos. */
    private void removeSubscription(Subscription subscription) {
        for (Folio folio : folios.findBySubscription_SubscriptionId(subscription.getSubscriptionId())) {
            folio.setSubscription(null);
        }
        // flush envía las desvinculaciones a SQL antes del DELETE para respetar las claves foráneas. No confirma la transacción.
        folios.flush();
        subscriptions.delete(subscription);
        // Ejecuta también el borrado antes de devolver el control al coordinador. El commit lo realiza Spring al salir.
        subscriptions.flush();
    }

    private ResponseStatusException missingClient() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Client not found.");
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
