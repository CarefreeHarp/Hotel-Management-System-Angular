package com.example.demo.service;

import com.example.demo.dto.response.RatingDTO;
import com.example.demo.dto.response.ReservationDTO;
import com.example.demo.dto.response.ReservationDetailDTO;
import com.example.demo.dto.response.BookingQuoteDTO;
import com.example.demo.dto.response.QuoteServiceDTO;
import com.example.demo.entities.Folio;
import com.example.demo.entities.FolioItem;
import com.example.demo.entities.enums.FolioConcept;
import com.example.demo.entities.Operator;
import com.example.demo.entities.Payment;
import com.example.demo.entities.Refund;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.Room;
import com.example.demo.entities.Service;
import com.example.demo.entities.enums.FolioStatus;
import com.example.demo.entities.enums.PaymentStatus;
import com.example.demo.entities.enums.RefundReason;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.exception.FieldException;
import com.example.demo.repository.FolioItemRepository;
import com.example.demo.repository.FolioRepository;
import com.example.demo.repository.PaymentRepository;
import com.example.demo.repository.RatingRepository;
import com.example.demo.repository.RefundRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;

/** Folios, cargos históricos, pagos y reembolsos. Participa en la transacción de la reserva. */
@Component
@Transactional
public class ReservationBillingService {
    private final TimeService timeService;
    private final FolioRepository folioRepository;
    private final FolioItemRepository folioItemRepository;
    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final BookingPaymentValidator paymentValidator;
    // El detalle incluye la calificación de la estancia para que la tarjeta la muestre sin otra consulta.
    private final RatingRepository ratingRepository;

    public ReservationBillingService(TimeService timeService, FolioRepository folioRepository,
            FolioItemRepository folioItemRepository, PaymentRepository paymentRepository,
            RefundRepository refundRepository, BookingPaymentValidator paymentValidator,
            RatingRepository ratingRepository) {
        this.timeService = timeService;
        this.folioRepository = folioRepository;
        this.folioItemRepository = folioItemRepository;
        this.paymentRepository = paymentRepository;
        this.refundRepository = refundRepository;
        this.paymentValidator = paymentValidator;
        this.ratingRepository = ratingRepository;
    }

    /** Crea los cargos con su precio contratado y registra el pago inicial si existe. */
    public void createFolio(Reservation reservation, Payment initialPayment, BigDecimal total) {
        LocalDateTime createdAt = reservation.getCreatedAt();
        Folio folio = folioRepository.save(Folio
            .builder()
                .reservation(reservation)
                .concept(FolioConcept.RESERVATION)
                .total(total)
                .issuedAt(createdAt)
                .status(FolioStatus.PENDING)
                .build());
        for (Service service : reservation.getServices()) {
            folioItemRepository.save(serviceCharge(folio, service, createdAt));
        }
        if (initialPayment == null) {
            return;
        }

        // Se guardan el importe y el resultado simulado, nunca los datos de tarjeta.
        paymentRepository.save(Payment
            .builder()
                .folio(folio)
            .amount(initialPayment.getAmount())
            .paymentMethod("CARD")
                .status(PaymentStatus.APPROVED)
            .paidAt(createdAt)
            .build());
        if (initialPayment
            .getAmount()
            .compareTo(total) == 0) {
            folio.setStatus(FolioStatus.PAID);
            reservation.setStatus(ReservationStatus.CONFIRMED);
        }
    }

    /** Crea el folio con los conceptos y precios aceptados al abrir el checkout. */
    public void createPaidWompiFolio(
        Reservation reservation,
        BookingQuoteDTO quote,
        BigDecimal amount,
        String transactionId
    ) {
        Folio folio = folioRepository.save(Folio
            .builder()
            .reservation(reservation)
            .concept(FolioConcept.RESERVATION)
            .total(quote.total())
            .issuedAt(reservation.getCreatedAt())
            .status(FolioStatus.PENDING)
            .build());
        for (QuoteServiceDTO charge : quote.services()) {
            Service service = reservation
                .getServices()
                .stream()
                .filter(selected -> selected.getServiceId().equals(charge.serviceId()))
                .findFirst()
                .orElseThrow();
            folioItemRepository.save(FolioItem
                .builder()
                .folio(folio)
                .service(service)
                .concept(charge.name())
                .unitPrice(charge.price())
                .quantity(1)
                .chargedAt(reservation.getCreatedAt())
                .build());
        }
        addVerifiedWompiPayment(
            reservation,
            amount,
            transactionId
        );
    }

    /** Recibe un abono ya verificado. El llamador vuelve a comprobar el saldo bajo el bloqueo de reserva. */
    public void addVerifiedWompiPayment(
        Reservation reservation,
        BigDecimal amount,
        String transactionId
    ) {
        savePayment(
            reservation,
            detail(reservation),
            amount,
            "WOMPI",
            null,
            transactionId
        );
    }

    /** Conserva precios contratados y devuelve el exceso pagado si el nuevo total disminuye. */
    public ReservationStatus updateFolio(Reservation current, Reservation input,
            BigDecimal nightlyPrice, List<Service> selectedServices, boolean financialChange) {
        ReservationDetailDTO previous = detail(current);
        Folio folio = folioRepository
            .findByReservation_ReservationId(current.getReservationId())
            .orElse(null);
        if (folio == null) {
            folio = folioRepository.save(Folio
                .builder()
                .reservation(current)
                    .concept(FolioConcept.RESERVATION)
                    .total(current.getTotal())
                    .issuedAt(current.getCreatedAt())
                    .status(FolioStatus.PENDING)
                    .build());
        }
        List<FolioItem> charges = new ArrayList<>(charges(folio));
        List<FolioItem> removed = removedServiceCharges(charges, selectedServices);
        charges.removeAll(removed);
        addNewServiceCharges(folio, charges, selectedServices);

        // La reserva conserva su bandera histórica, incluso si el cliente canceló AtlanPlus+.
        current.updateTotal(stayTotal(input, nightlyPrice).add(chargesTotal(charges)));
        BigDecimal total = current.getTotal();
        folio.setTotal(total);
        BigDecimal paid = previous.paidTotal().subtract(pendingRefundsTotal(refunds(folio)));
        checkBalance(input.getStatus(), total, paid);
        ReservationStatus status = input.getStatus();
        // Si una reserva confirmada y pagada aumenta de precio, vuelve a quedar pendiente de pago.
        // Un huésped ya alojado sigue CHECKED_IN: su nuevo saldo se cobra antes del check-out.
        if (financialChange && paid.signum() > 0 && previous
            .total()
            .compareTo(paid) == 0
                && total.compareTo(paid) > 0 && status == ReservationStatus.CONFIRMED) {
            status = ReservationStatus.PENDING;
        }
        folioItemRepository.deleteAll(removed);
        folioItemRepository.saveAll(charges);
        if (status == ReservationStatus.CANCELLED) {
            // La edición del personal comparte la devolución idempotente bajo el bloqueo de la reserva.
            cancelFolio(current.getReservationId());
        } else {
            // Lo pagado ya descuenta devoluciones aprobadas y pendientes para no duplicar importes.
            if (total.compareTo(paid) < 0) {
                saveRefund(folio, paid.subtract(total), RefundReason.MODIFICATION);
                paid = total;
            }
            // Una reducción puede terminar de cubrir una reserva que antes estaba pendiente.
            if (status == ReservationStatus.PENDING && total.compareTo(paid) == 0) {
                status = ReservationStatus.CONFIRMED;
            }
            folio.setStatus(folioStatus(status, total, paid));
        }
        return status;
    }

    /** Los servicios conservados y cargos independientes mantienen sus precios históricos. */
    private List<FolioItem> removedServiceCharges(List<FolioItem> charges, List<Service> selectedServices) {
        List<Integer> selectedIds = new ArrayList<>();
        for (Service service : selectedServices) {
            selectedIds.add(service.getServiceId());
        }
        List<FolioItem> removed = new ArrayList<>();
        for (FolioItem charge : charges) {
            if (charge.getService() != null && !selectedIds.contains(charge
                .getService()
                .getServiceId())) {
                removed.add(charge);
            }
        }
        return removed;
    }

    /** Solo los servicios nuevos reciben el precio vigente del catálogo al crear el cargo. */
    private void addNewServiceCharges(Folio folio, List<FolioItem> charges, List<Service> selectedServices) {
        for (Service service : selectedServices) {
            boolean alreadyCharged = false;
            for (FolioItem charge : charges) {
                if (charge.getService() != null && charge
                    .getService()
                    .getServiceId()
                    .equals(service.getServiceId())) {
                    alreadyCharged = true;
                    break;
                }
            }
            if (!alreadyCharged) {
                charges.add(serviceCharge(folio, service, timeService.getCurrentDateTime()));
            }
        }
    }

    /**
     * Devuelve el pagado neto y cancela el folio bajo el bloqueo de la reserva que
     * mantiene el servicio coordinador. Repetir o concurrir la cancelación no
     * duplica importes ya devueltos. No crea folios ni reembolsos de importe cero.
     */
    public void cancelFolio(Integer reservationId) {
        Folio folio = folioRepository
            .findByReservation_ReservationId(reservationId)
            .orElse(null);
        if (folio == null) {
            return;
        }
        BigDecimal paid = approvedPaymentsTotal(payments(folio));
        BigDecimal reservedRefunds = allocatedRefundsTotal(refunds(folio));
        BigDecimal remainingRefund = paid.subtract(reservedRefunds);
        if (remainingRefund.signum() > 0) {
            saveRefund(folio, remainingRefund, RefundReason.CANCELLATION);
        }
        folio.setStatus(FolioStatus.CANCELLED);
    }

    /** Registra un abono nuevo. El coordinador mantiene bloqueada la reserva durante toda la operación. */
    public void addCardPayment(Reservation reservation, Payment input) {
        ReservationDetailDTO previous = detail(reservation);
        paymentValidator.validateAdditional(input, previous.balance());
        // El servidor decide el método y el operario: los campos enviados por el cliente no alteran el registro.
        savePayment(reservation, previous, input.getAmount(), "CARD", null, null);
    }

    /** Un pago presencial usa el mismo saldo y folio. El operario queda en el historial. */
    public void addCashPayment(Reservation reservation, Operator operator, BigDecimal amount) {
        ReservationDetailDTO previous = detail(reservation);
        paymentValidator.validateCash(amount, previous.balance());
        savePayment(reservation, previous, amount, "CASH", operator, null);
    }

    private void savePayment(Reservation reservation, ReservationDetailDTO previous,
            BigDecimal amount, String method, Operator operator, String transactionId) {
        Folio folio = folioRepository
            .findByReservation_ReservationId(reservation.getReservationId())
            .orElse(null);
        if (folio == null) {
            // Las reservas de demostración pueden no tener folio. Se conservan sus servicios al crearlo.
            createFolio(reservation, null, previous.total());
            folio = folioRepository
                .findByReservation_ReservationId(reservation.getReservationId())
                .orElseThrow();
        }
        // Cada abono crea una fila. los pagos y reembolsos anteriores se conservan.
        paymentRepository.save(Payment
            .builder()
            .folio(folio)
            .operator(operator)
            .amount(amount)
                .paymentMethod(method)
            .wompiTransactionId(transactionId)
            .status(PaymentStatus.APPROVED)
            .paidAt(timeService.getCurrentDateTime())
            .build());
        BigDecimal paid = previous
            .total()
            .subtract(previous.balance())
            .add(amount);
        folio.setStatus(folioStatus(reservation.getStatus(), previous.total(), paid));
        // compareTo compara el importe sin exigir la misma escala. 100.0 y 100.00 satisfacen el mismo total.
        if (reservation.getStatus() == ReservationStatus.PENDING && previous
            .total()
            .compareTo(paid) == 0) {
            reservation.setStatus(ReservationStatus.CONFIRMED);
        }
    }

    /** Devuelve efectivo primero y reparte el resto entre los cobros originales del folio. */
    private void saveRefund(
        Folio folio,
        BigDecimal amount,
        RefundReason reason
    ) {
        List<Payment> paid = payments(folio);
        List<Refund> existing = refunds(folio);
        BigDecimal cash = availableForRefund(
            paid,
            existing,
            "CASH",
            null
        ).min(amount);
        if (cash.signum() > 0) {
            saveRefundRow(folio, cash, "CASH", reason, null);
            amount = amount.subtract(cash);
        }
        BigDecimal historicalCard = availableForRefund(
            paid,
            existing,
            "CARD",
            null
        ).min(amount);
        if (historicalCard.signum() > 0) {
            saveRefundRow(folio, historicalCard, "CARD", reason, null);
            amount = amount.subtract(historicalCard);
        }
        // Las devoluciones de Wompi deben referenciar cada cobro, incluso cuando solo se devuelve una parte.
        for (Payment payment : paid) {
            String transactionId = payment.getWompiTransactionId();
            if (amount.signum() == 0) {
                break;
            }
            if (payment.getStatus() != PaymentStatus.APPROVED || transactionId == null) {
                continue;
            }
            BigDecimal part = availableForRefund(
                List.of(payment),
                existing,
                "WOMPI",
                transactionId
            ).min(amount);
            if (part.signum() > 0) {
                saveRefundRow(folio, part, "WOMPI", reason, transactionId);
                amount = amount.subtract(part);
            }
        }
    }

    private BigDecimal availableForRefund(
        List<Payment> payments,
        List<Refund> refunds,
        String method,
        String transactionId
    ) {
        BigDecimal available = BigDecimal.ZERO;
        for (Payment payment : payments) {
            if (payment.getStatus() == PaymentStatus.APPROVED && method.equals(payment.getPaymentMethod())) {
                available = available.add(payment.getAmount());
            }
        }
        for (Refund refund : refunds) {
            if (method.equals(refund.getRefundMethod()) && refund.getStatus() != PaymentStatus.REJECTED
                    && Objects.equals(transactionId, refund.getWompiTransactionId())) {
                available = available.subtract(refund.getAmount());
            }
        }
        return available.max(BigDecimal.ZERO);
    }

    /** Un reembolso externo permanece pendiente hasta que Wompi confirme su resultado. */
    private void saveRefundRow(
        Folio folio,
        BigDecimal amount,
        String method,
        RefundReason reason,
        String transactionId
    ) {
        refundRepository.save(Refund
            .builder()
            .folio(folio)
            .amount(amount)
            .refundMethod(method)
            .reason(reason)
            .status(transactionId == null ? PaymentStatus.APPROVED : PaymentStatus.PENDING)
            .wompiTransactionId(transactionId)
            .notes("")
            .refundedAt(timeService.getCurrentDateTime())
            .build());
    }

    public void deleteFolio(Integer reservationId) {
        Folio folio = folioRepository
            .findByReservation_ReservationId(reservationId)
            .orElse(null);
        if (folio == null) {
            return;
        }
        if (refunds(folio).stream().anyMatch(refund -> refund.getWompiTransactionId() != null
                && refund.getStatus() == PaymentStatus.PENDING)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This reservation has a Wompi refund in progress.");
        }
        // Las referencias se eliminan antes que el folio para respetar las llaves foráneas.
        paymentRepository.deleteAll(payments(folio));
        folioItemRepository.deleteAll(charges(folio));
        folioRepository.delete(folio);
        // Ejecuta los borrados pendientes para detectar restricciones aquí. flush no equivale a commit.
        folioRepository.flush();
    }

    /** Compone el detalle con cargos, pagos y reembolsos. Devuelve pagado neto y saldo cero para reservas canceladas. */
    public ReservationDetailDTO detail(Reservation reservation) {
        Folio folio = folioRepository
            .findByReservation_ReservationId(reservation.getReservationId())
            .orElse(null);
        List<FolioItem> charges = charges(folio);
        List<Payment> payments = payments(folio);
        List<Refund> refunds = refunds(folio);
        long nights = ChronoUnit
            .DAYS
            .between(
            reservation.getCheckInDate(),
            reservation.getCheckOutDate()
        );
        // Las reservas de demostración sin folio aún toman sus cargos de los servicios asociados.
        List<ReservationDetailDTO.ChargeDTO> chargeViews = new ArrayList<>();
        if (folio == null) {
            for (Service service : reservation.getServices()) {
                chargeViews.add(ReservationDetailDTO
                    .ChargeDTO
                    .fromService(service));
            }
        } else {
            for (FolioItem item : charges) {
                chargeViews.add(ReservationDetailDTO
                    .ChargeDTO
                    .fromFolioItem(item));
            }
        }
        BigDecimal total = folio == null ? reservation.getTotal() : folio.getTotal();
        // El precio sin descuento solo se calcula para la respuesta. No existe una columna para guardarlo.
        // El total beneficiado representa el 80 %. Dividir por 0,80 recupera el importe mostrado a dos decimales.
        BigDecimal original = total;
        if (reservation.isDiscountApplied()) {
            original = total.divide(
                new BigDecimal("0.80"),
                2,
                RoundingMode.HALF_UP
            );
        }
        BigDecimal refunded = approvedRefundsTotal(refunds);
        // Pagado es lo aprobado menos lo devuelto. Se conservan ambos movimientos para no perder el historial.
        BigDecimal paid = approvedPaymentsTotal(payments).subtract(refunded);
        List<ReservationDetailDTO.PaymentViewDTO> paymentViews = new ArrayList<>();
        for (Payment payment : payments) {
            paymentViews.add(ReservationDetailDTO
                .PaymentViewDTO
                .fromPayment(payment));
        }
        List<ReservationDetailDTO.RefundViewDTO> refundViews = new ArrayList<>();
        for (Refund refund : refunds) {
            refundViews.add(ReservationDetailDTO
                .RefundViewDTO
                .fromRefund(refund));
        }
        // Cancelar conserva el total contratado como historial, pero ya no exige pagar la estancia.
        BigDecimal balance = reservation.getStatus() == ReservationStatus.CANCELLED
                ? BigDecimal.ZERO : total
                    .subtract(paid)
                    .add(pendingRefundsTotal(refunds))
                    .max(BigDecimal.ZERO);
        Room room = reservation.getRoom();
        return new ReservationDetailDTO(
            ReservationDTO.fromReservation(reservation),
            reservation.getClient() == null ? null : reservation
                .getClient()
                .getClientId(),
            room == null ? null : room.getFloor(),
            room == null ? null : room
                .getRoomType()
                .getMaxCapacity(),
            reservation.getCreatedAt(),
            reservation.getNightlyPrice(),
            nights,
            folio == null ? null : folio.getFolioId(),
            folio == null ? null : folio
                .getStatus()
                .name(),
            folio == null ? null : folio.getIssuedAt(),
            original,
            total,
            paid,
            refunded,
            balance,
            chargeViews,
            paymentViews,
            refundViews,
            room == null ? null : room
                .getRoomType()
                .getMainPhoto(),
            reservation.isDiscountApplied(),
            ratingRepository
                .findByReservation_ReservationId(reservation.getReservationId())
                .map(RatingDTO::fromRating)
                .orElse(null)
        );
    }

    private void checkBalance(ReservationStatus status, BigDecimal total, BigDecimal paid) {
        if (status == ReservationStatus.CHECKED_OUT && total.compareTo(paid) > 0) {
            throw new FieldException(HttpStatus.BAD_REQUEST, "status",
                    "Check-out is not allowed while the reservation has an outstanding balance. Settle the balance first.");
        }
    }

    private FolioStatus folioStatus(ReservationStatus status, BigDecimal total, BigDecimal paid) {
        if (status == ReservationStatus.CANCELLED) {
            return FolioStatus.CANCELLED;
        }
        return total.compareTo(paid) == 0 ? FolioStatus.PAID : FolioStatus.PENDING;
    }

    private List<FolioItem> charges(Folio folio) {
        return folio == null ? List.of()
                : folioItemRepository.findByFolio_FolioIdOrderByChargedAtAsc(folio.getFolioId());
    }

    private List<Payment> payments(Folio folio) {
        return folio == null ? List.of()
                : paymentRepository.findByFolio_FolioIdOrderByPaidAtAsc(folio.getFolioId());
    }

    private List<Refund> refunds(Folio folio) {
        return folio == null ? List.of()
                : refundRepository.findByFolio_FolioIdOrderByRefundedAtAsc(folio.getFolioId());
    }

    /** Solo las operaciones aprobadas afectan el dinero recibido o devuelto. */
    private BigDecimal approvedPaymentsTotal(List<Payment> payments) {
        BigDecimal total = BigDecimal.ZERO;
        for (Payment payment : payments) {
            if (payment.getStatus() == PaymentStatus.APPROVED) {
                total = total.add(payment.getAmount());
            }
        }
        return total;
    }

    private BigDecimal approvedRefundsTotal(List<Refund> refunds) {
        BigDecimal total = BigDecimal.ZERO;
        for (Refund refund : refunds) {
            if (refund.getStatus() == PaymentStatus.APPROVED) {
                total = total.add(refund.getAmount());
            }
        }
        return total;
    }

    // Lo pendiente compromete parte del pago para el saldo de la estancia, sin contabilizarlo como devuelto.
    private BigDecimal pendingRefundsTotal(List<Refund> refunds) {
        BigDecimal total = BigDecimal.ZERO;
        for (Refund refund : refunds) {
            if (refund.getStatus() == PaymentStatus.PENDING && refund.getWompiTransactionId() != null) {
                total = total.add(refund.getAmount());
            }
        }
        return total;
    }

    private BigDecimal allocatedRefundsTotal(List<Refund> refunds) {
        BigDecimal total = BigDecimal.ZERO;
        for (Refund refund : refunds) {
            if (refund.getStatus() != PaymentStatus.REJECTED) {
                total = total.add(refund.getAmount());
            }
        }
        return total;
    }

    // DAYS cuenta noches entre las fechas sin incluir la salida, no horas transcurridas entre dos instantes.
    private BigDecimal stayTotal(Reservation reservation, BigDecimal nightlyPrice) {
        long nights = ChronoUnit
            .DAYS
            .between(reservation.getCheckInDate(), reservation.getCheckOutDate());
        return nightlyPrice.multiply(BigDecimal.valueOf(nights));
    }

    private BigDecimal chargesTotal(List<FolioItem> charges) {
        BigDecimal total = BigDecimal.ZERO;
        for (FolioItem item : charges) {
            total = total.add(chargeTotal(item));
        }
        return total;
    }

    // BigDecimal no se modifica al sumar o multiplicar. Cada operación devuelve un nuevo importe.
    private BigDecimal chargeTotal(FolioItem item) {
        return item
            .getUnitPrice()
            .multiply(BigDecimal.valueOf(item.getQuantity()));
    }

    private FolioItem serviceCharge(Folio folio, Service service, LocalDateTime chargedAt) {
        return FolioItem
            .builder()
            .folio(folio)
            .service(service)
            .concept(service.getName())
                .unitPrice(service.getPrice())
            .quantity(1)
            .chargedAt(chargedAt)
            .build();
    }

}
