package com.example.demo.dto.response;

import com.example.demo.entities.FolioItem;
import com.example.demo.entities.Payment;
import com.example.demo.entities.Refund;
import com.example.demo.entities.Service;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Reúne la estancia y los movimientos que necesita la pantalla de detalle.
 * Los importes de servicios provienen de sus cargos históricos. Los datos de tarjeta no se incluyen.
 * Los cálculos del saldo y la selección del folio permanecen en el servicio de facturación.
 */
public record ReservationDetailDTO(
    ReservationDTO reservation,
    Integer clientId,
    Integer roomFloor,
    Integer maxCapacity,
    LocalDateTime createdAt,
    BigDecimal nightlyPrice,
    long nights,
    Integer folioId,
    String folioStatus,
    LocalDateTime issuedAt,
    BigDecimal subtotal,
    BigDecimal total,
    BigDecimal paidTotal,
    BigDecimal refundedTotal,
    BigDecimal balance,
    List<ChargeDTO> charges,
    List<PaymentViewDTO> payments,
    List<RefundViewDTO> refunds,
    String roomTypeMainPhoto,
    boolean discountApplied,
    // Calificación de la estancia. Es null hasta que el cliente la envía después del check-out.
    RatingDTO rating
) {
    public record ChargeDTO(
        Integer itemId,
        Integer serviceId,
        String concept,
        Integer quantity,
        BigDecimal unitPrice,
        BigDecimal subtotal,
        LocalDateTime chargedAt
    ) {
        /** Proyecta un servicio de las reservas antiguas que todavía no tienen folio. */
        public static ChargeDTO fromService(Service service) {
            return new ChargeDTO(
                null,
                service.getServiceId(),
                service.getName(),
                1,
                service.getPrice(),
                service.getPrice(),
                null
            );
        }

        /** Conserva el concepto y la tarifa registrados en el cargo, aunque cambie el catálogo. */
        public static ChargeDTO fromFolioItem(FolioItem item) {
            BigDecimal subtotal = item
                .getUnitPrice()
                .multiply(BigDecimal.valueOf(item.getQuantity()));
            return new ChargeDTO(
                item.getItemId(),
                item.getService() == null ? null : item
                    .getService()
                    .getServiceId(),
                item.getConcept(),
                item.getQuantity(),
                item.getUnitPrice(),
                subtotal,
                item.getChargedAt()
            );
        }
    }

    public record RefundViewDTO(
        Integer refundId,
        BigDecimal amount,
        String refundMethod,
        String reason,
        String status,
        String notes,
        LocalDateTime refundedAt,
        String operatorName
    ) {
        /** Usa una etiqueta de autoservicio cuando no hay un operador asociado al reembolso. */
        public static RefundViewDTO fromRefund(Refund refund) {
            String name = refund.getOperator() == null ? "Client self-service"
                    : refund
                        .getOperator()
                        .getName() + " " + refund
                        .getOperator()
                        .getLastName();
            return new RefundViewDTO(
                refund.getRefundId(),
                refund.getAmount(),
                refund.getRefundMethod(),
                refund
                    .getReason()
                    .name(),
                refund
                    .getStatus()
                    .name(),
                refund.getNotes() == null ? "" : refund.getNotes(),
                refund.getRefundedAt(),
                name
            );
        }
    }

    public record PaymentViewDTO(
        Integer paymentId,
        BigDecimal amount,
        String paymentMethod,
        String status,
        LocalDateTime paidAt,
        String operatorName
    ) {
        /** Expone el movimiento sin incluir los campos transitorios de la tarjeta. */
        public static PaymentViewDTO fromPayment(Payment payment) {
            String name = payment.getOperator() == null ? "Client self-service"
                    : payment
                        .getOperator()
                        .getName() + " " + payment
                        .getOperator()
                        .getLastName();
            return new PaymentViewDTO(
                payment.getPaymentId(),
                payment.getAmount(),
                payment.getPaymentMethod(),
                payment
                    .getStatus()
                    .name(),
                payment.getPaidAt(),
                name
            );
        }
    }
}
