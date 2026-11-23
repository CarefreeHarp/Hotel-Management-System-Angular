package com.example.demo.service;

import com.example.demo.dto.request.WompiBookingRequestDTO;
import com.example.demo.dto.request.WompiSubscriptionRequestDTO;
import com.example.demo.dto.response.BookingQuoteDTO;
import com.example.demo.dto.response.WompiCheckoutDTO;
import com.example.demo.dto.response.WompiPaymentResultDTO;
import com.example.demo.entities.Client;
import com.example.demo.entities.RoomHold;
import com.example.demo.entities.Refund;
import com.example.demo.entities.Subscription;
import com.example.demo.entities.WompiPayment;
import com.example.demo.entities.WompiPayment.Kind;
import com.example.demo.entities.WompiPayment.Status;
import com.example.demo.entities.enums.PaymentStatus;
import com.example.demo.repository.ClientRepository;
import com.example.demo.repository.RefundRepository;
import com.example.demo.repository.WompiPaymentRepository;
import com.example.demo.service.WompiGateway.RefundResult;
import com.example.demo.service.WompiGateway.Transaction;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class WompiPaymentService {
    private static final Duration BALANCE_CHECKOUT_DURATION = Duration.ofMinutes(15);
    private static final Duration RECHECK_DELAY = Duration.ofSeconds(45);
    private static final Duration UNSURE_REFUND_DELAY = Duration.ofMinutes(2);
    private static final Set<Status> ACTIVE_SUBSCRIPTION_ATTEMPTS = Set.of(Status.QUEUED, Status.PENDING);
    private static final Set<Status> BACKGROUND_WORK = Set.of(
        Status.QUEUED,
        Status.PENDING,
        Status.REFUND_REQUIRED,
        Status.REFUND_SUBMITTED
    );
    private static final Logger LOGGER = LoggerFactory.getLogger(WompiPaymentService.class);

    private final WompiPaymentRepository payments;
    private final ClientRepository clients;
    private final RefundRepository refunds;
    private final BookingService booking;
    private final ReservationServiceImpl reservations;
    private final ReservationNotificationService reservationNotifications;
    private final SubscriptionService subscriptions;
    private final BookingPaymentValidator validator;
    private final WompiGateway gateway;
    private final ObjectMapper mapper;
    private final TransactionTemplate transactions;

    public WompiPaymentService(
        WompiPaymentRepository payments,
        ClientRepository clients,
        RefundRepository refunds,
        BookingService booking,
        ReservationServiceImpl reservations,
        ReservationNotificationService reservationNotifications,
        SubscriptionService subscriptions,
        BookingPaymentValidator validator,
        WompiGateway gateway,
        ObjectMapper mapper,
        PlatformTransactionManager transactionManager
    ) {
        this.payments = payments;
        this.clients = clients;
        this.refunds = refunds;
        this.booking = booking;
        this.reservations = reservations;
        this.reservationNotifications = reservationNotifications;
        this.subscriptions = subscriptions;
        this.validator = validator;
        this.gateway = gateway;
        this.mapper = mapper;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    /** Conserva el precio y la habitación del checkout durante la redirección y ante eventos tardíos. */
    @Transactional
    public WompiCheckoutDTO startBookingCheckout(WompiBookingRequestDTO request) {
        RoomHold hold = booking.requireHold(request.stay());
        List<Integer> serviceIds = request.services() == null ? List.of() : request
            .services()
            .stream()
            .map(service -> service == null ? null : service.serviceId())
            .toList();
        BookingQuoteDTO quote = booking.quoteReservation(
            request.stay().room().roomType().roomTypeId(),
            hold.getCheckIn(),
            hold.getCheckOut(),
            request.stay().guestCount(),
            serviceIds,
            hold.getClientId()
        );
        validator.validateWompiAmount(
            request.amount(),
            quote.total(),
            false
        );
        WompiPayment attempt = newAttempt(
            Kind.BOOKING,
            hold.getClientId(),
            request.amount(),
            Status.OPEN
        );
        attempt.setRoomId(hold.getRoomId());
        attempt.setExpiresAt(hold.getExpiresAt());
        attempt.setBookingQuote(mapper.writeValueAsString(quote));
        WompiCheckoutDTO checkout = gateway.checkout(attempt);
        payments.save(attempt);
        return checkout;
    }

    /** Firma un abono contra el saldo actual. Al volver de Wompi el saldo se verifica de nuevo. */
    @Transactional
    public WompiCheckoutDTO startBalanceCheckout(
        Integer reservationId,
        Integer clientId,
        BigDecimal amount
    ) {
        BigDecimal balance = reservations.balanceForWompi(
            reservationId,
            clientId
        );
        validator.validateWompiAmount(
            amount,
            balance,
            true
        );
        WompiPayment attempt = newAttempt(
            Kind.RESERVATION_BALANCE,
            clientId,
            amount,
            Status.OPEN
        );
        attempt.setReservationId(reservationId);
        attempt.setExpiresAt(Instant.now().plus(BALANCE_CHECKOUT_DURATION));
        WompiCheckoutDTO checkout = gateway.checkout(attempt);
        payments.save(attempt);
        return checkout;
    }

    /** Registra el medio que el cliente autorizó y persiste el cobro antes de enviarlo a Wompi. */
    public WompiPaymentResultDTO startSubscriptionPayment(
        Integer clientId,
        Kind kind,
        WompiSubscriptionRequestDTO authorization
    ) {
        WompiPayment attempt = transactions.execute(transaction -> {
            Subscription plan = subscriptions.prepareWompiSubscription(
                clientId,
                kind
            );
            if (payments.existsByClientIdAndKindInAndStatusIn(
                clientId,
                List.of(Kind.SUBSCRIBE, Kind.SETTLE, Kind.RENEW),
                ACTIVE_SUBSCRIPTION_ATTEMPTS
            )) {
                throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "A subscription payment is already being processed."
                );
            }
            Client client = clients.findById(clientId).orElseThrow(WompiPaymentService::missingPayment);
            Long source = gateway.createCardSource(
                client.getEmail(),
                authorization
            );
            WompiPayment queued = newAttempt(
                kind,
                clientId,
                SubscriptionService.PRICE,
                Status.QUEUED
            );
            if (plan != null) {
                queued.setSubscriptionId(plan.getSubscriptionId());
                queued.setRenewalDate(plan.getRenewalDate());
            }
            queued.setPaymentSourceId(source);
            return payments.save(queued);
        });
        if (attempt == null) {
            throw new IllegalStateException("Could not persist subscription payment.");
        }
        processSafely(attempt.getReference());
        return readPayment(
            clientId,
            attempt.getReference()
        );
    }

    /** El webhook autentica la entrega y consulta el ID con la llave privada antes de aceptar su resultado. */
    public void receiveEvent(JsonNode event) {
        gateway.validateEvent(event);
        if (!"transaction.updated".equals(event.path("event").asString())) {
            return;
        }
        String id = event.path("data").path("transaction").path("id").asString();
        if (id.isBlank() || id.length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing Wompi transaction ID.");
        }
        Transaction verified = gateway.readTransaction(id);
        applyTransaction(verified);
    }

    /** El regreso solo aporta un ID. Se verifica por API y la referencia debe pertenecer a la sesión. */
    public WompiPaymentResultDTO verifyReturnedPayment(
        Integer clientId,
        String reference,
        String transactionId
    ) {
        WompiPaymentResultDTO attempt = ownPaymentResult(
            clientId,
            reference
        );
        if (acceptsProviderResult(attempt.status())) {
            Transaction verified = gateway.readTransaction(transactionId);
            if (!reference.equals(verified.reference())) {
                throw missingPayment();
            }
            applyTransaction(verified);
        }
        return readPayment(
            clientId,
            reference
        );
    }

    public WompiPaymentResultDTO readPayment(
        Integer clientId,
        String reference
    ) {
        return ownPaymentResult(
            clientId,
            reference
        );
    }

    // La tarea consulta lotes pequeños. Cada intento persiste su estado antes de ejecutar efectos externos.
    @Scheduled(fixedDelay = 5000)
    public void processWompiPayments() {
        for (String reference : payments.findReferencesToProcess(
            BACKGROUND_WORK,
            Instant.now(),
            PageRequest.of(0, 10)
        )) {
            processSafely(reference);
        }
    }

    // Los reembolsos de reservas ya formalizadas actualizan la fila visible en el folio.
    @Scheduled(fixedDelay = 5000)
    public void processReservationRefunds() {
        for (Integer id : refunds.findUnsubmittedWompiRefundIds(PaymentStatus.PENDING, PageRequest.of(0, 10))) {
            try {
                submitReservationRefund(id);
            } catch (RuntimeException error) {
                LOGGER.warn("Wompi reservation refund {} needs reconciliation ({})", id, error.getClass().getSimpleName());
            }
        }
    }

    private void submitReservationRefund(Integer refundId) {
        Refund refund = transactions.execute(transaction -> {
            Refund current = refunds.lockRefund(refundId).orElse(null);
            if (current == null || current.getWompiSubmittedAt() != null
                    || current.getStatus() != PaymentStatus.PENDING) {
                return null;
            }
            current.setWompiSubmittedAt(Instant.now());
            return current;
        });
        if (refund == null) {
            return;
        }
        RefundResult result = gateway.refund(
            refund.getWompiTransactionId(),
            WompiGateway.cents(refund.getAmount()),
            "ATL-refund-" + refundId
        );
        transactions.executeWithoutResult(transaction -> {
            Refund current = refunds.lockRefund(refundId).orElseThrow();
            current.setWompiRefundId(result.id());
            switch (result.status()) {
                case "APPROVED" -> {
                    current.setStatus(PaymentStatus.APPROVED);
                    // El aviso queda en la misma transacción que el resultado aprobado del proveedor.
                    reservationNotifications.wompiRefundApproved(current);
                }
                case "DECLINED", "ERROR", "CANCELLED" -> current.setStatus(PaymentStatus.REJECTED);
                default -> {
                    // Wompi aún no ha confirmado una devolución. Se conserva el identificador para conciliar.
                }
            }
        });
    }

    private void processSafely(String reference) {
        try {
            processAttempt(reference);
        } catch (RuntimeException error) {
            // Un fallo de red puede haber ocurrido después de aceptar un cargo. Se conserva la misma referencia.
            LOGGER.warn("Could not process Wompi payment {} ({})", reference, error.getClass().getSimpleName());
        }
    }

    private void processAttempt(String reference) {
        Work work = transactions.execute(transaction -> claimWork(reference));
        if (work == null) {
            return;
        }
        WompiPayment attempt = work.attempt();
        switch (work.status()) {
            case QUEUED -> {
                Client client = clients.findById(attempt.getClientId()).orElse(null);
                if (client == null) {
                    transactions.executeWithoutResult(transaction -> payments
                        .lockByReference(reference)
                        .filter(current -> current.getStatus() == Status.QUEUED)
                        .ifPresent(current -> current.setStatus(Status.DECLINED)));
                    return;
                }
                applyTransaction(gateway.createSourceTransaction(
                    attempt,
                    client.getEmail()
                ));
            }
            case PENDING -> applyTransaction(gateway.readTransaction(attempt.getTransactionId()));
            case REFUND_REQUIRED -> submitRefund(attempt);
            default -> throw new IllegalStateException("Unsupported Wompi background operation.");
        }
    }

    private Work claimWork(String reference) {
        WompiPayment attempt = payments.lockByReference(reference).orElse(null);
        Instant now = Instant.now();
        if (attempt == null || !BACKGROUND_WORK.contains(attempt.getStatus())
                || attempt.getNextCheckAt().isAfter(now)) {
            return null;
        }
        Status current = attempt.getStatus();
        if (current == Status.REFUND_SUBMITTED) {
            // Un reembolso con respuesta incierta necesita conciliación. No se repite un POST que pudo ser aceptado.
            attempt.setStatus(Status.REFUND_REVIEW);
            return null;
        }
        if (current == Status.REFUND_REQUIRED) {
            attempt.setStatus(Status.REFUND_SUBMITTED);
            attempt.setNextCheckAt(now.plus(UNSURE_REFUND_DELAY));
        } else {
            attempt.setNextCheckAt(now.plus(RECHECK_DELAY));
        }
        return new Work(
            attempt,
            current
        );
    }

    private void submitRefund(WompiPayment attempt) {
        RefundResult result = gateway.refund(
            attempt.getTransactionId(),
            attempt.getAmountInCents(),
            "ATL-refund-" + attempt.getReference()
        );
        transactions.executeWithoutResult(transaction -> {
            WompiPayment current = payments.lockByReference(attempt.getReference()).orElseThrow();
            if (current.getStatus() != Status.REFUND_SUBMITTED) {
                return;
            }
            current.setRefundId(result.id());
            if ("APPROVED".equals(result.status())) {
                current.setStatus(Status.REFUNDED);
            } else if (!"PENDING".equals(result.status())) {
                current.setStatus(Status.REFUND_REVIEW);
            }
        });
    }

    private void applyTransaction(Transaction verified) {
        transactions.executeWithoutResult(transaction -> {
            WompiPayment attempt = payments.lockByReference(verified.reference()).orElse(null);
            if (attempt == null || !acceptsProviderResult(attempt.getStatus())) {
                return;
            }
            if (attempt.getAmountInCents() != verified.amountInCents()
                    || !WompiGateway.CURRENCY.equals(verified.currency())
                    || (attempt.getTransactionId() != null && !attempt.getTransactionId().equals(verified.id()))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Wompi transaction does not match this payment.");
            }
            attempt.setTransactionId(verified.id());
            switch (verified.status()) {
                case "PENDING" -> {
                    attempt.setNextCheckAt(Instant.now().plus(RECHECK_DELAY));
                    attempt.setStatus(Status.PENDING);
                }
                case "APPROVED" -> {
                    boolean applied = applyApprovedPayment(attempt);
                    attempt.setStatus(applied ? Status.APPROVED : Status.REFUND_REQUIRED);
                    attempt.setNextCheckAt(Instant.now());
                }
                case "DECLINED", "VOIDED", "ERROR" -> {
                    if (attempt.getKind() == Kind.RENEW) {
                        subscriptions.applyWompiSubscription(attempt, false);
                    }
                    attempt.setStatus(Status.DECLINED);
                }
                default -> throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unexpected Wompi transaction status.");
            }
        });
    }

    private boolean applyApprovedPayment(WompiPayment attempt) {
        BigDecimal amount = BigDecimal.valueOf(attempt.getAmountInCents(), 2);
        return switch (attempt.getKind()) {
            case BOOKING -> {
                BookingQuoteDTO quote = mapper.readValue(
                    attempt.getBookingQuote(),
                    BookingQuoteDTO.class
                );
                Integer reservationId = booking.confirmPaidBooking(
                    attempt.getClientId(),
                    attempt.getRoomId(),
                    quote,
                    amount,
                    attempt.getTransactionId()
                );
                attempt.setReservationId(reservationId);
                yield reservationId != null;
            }
            case RESERVATION_BALANCE -> reservations.applyWompiBalance(
                attempt.getReservationId(),
                attempt.getClientId(),
                amount,
                attempt.getTransactionId()
            );
            case SUBSCRIBE, SETTLE, RENEW -> subscriptions.applyWompiSubscription(
                attempt,
                true
            );
        };
    }

    private boolean acceptsProviderResult(Status status) {
        return status == Status.OPEN || status == Status.QUEUED || status == Status.PENDING;
    }

    private WompiPaymentResultDTO ownPaymentResult(
        Integer clientId,
        String reference
    ) {
        return payments
            .findResultByReferenceAndClientId(
                reference,
                clientId,
                Status.APPROVED
            )
            .orElseThrow(WompiPaymentService::missingPayment);
    }

    private WompiPayment newAttempt(
        Kind kind,
        Integer clientId,
        BigDecimal amount,
        Status initialStatus
    ) {
        return WompiPayment
            .builder()
            .reference("ATL-" + UUID.randomUUID())
            .kind(kind)
            .clientId(clientId)
            .amountInCents(WompiGateway.cents(amount))
            .status(initialStatus)
            .nextCheckAt(Instant.now())
            .build();
    }

    private static ResponseStatusException missingPayment() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found.");
    }

    private record Work(
        WompiPayment attempt,
        Status status
    ) {}
}
