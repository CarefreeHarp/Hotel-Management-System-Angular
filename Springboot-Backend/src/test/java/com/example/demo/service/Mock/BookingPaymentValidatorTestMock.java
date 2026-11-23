package com.example.demo.service.Mock;

import com.example.demo.exception.FieldException;
import com.example.demo.service.BookingPaymentValidator;
import com.example.demo.service.TimeService;
import java.math.BigDecimal;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;

/**
 * U02. Importes que el hotel acepta cobrar: en efectivo en recepción y en el checkout de Wompi. El mínimo
 * habitual es COP 100.000, pero el último abono puede ser menor para saldar el resto exacto. Nunca se cobra
 * más que el saldo, con más de dos decimales ni sobre una reserva ya pagada. El validador no usa el reloj
 * para los importes; las fechas de tarjeta ya no se reciben porque Wompi tokeniza la tarjeta.
 */
public class BookingPaymentValidatorTestMock {

    private final BookingPaymentValidator validator = new BookingPaymentValidator(new TimeService(event -> { }));

    @ParameterizedTest(name = "saldo {1}: cobrar {0} en efectivo se acepta")
    @CsvSource({
        "100000, 150000",
        "150000, 150000",
        "70000, 70000",
        "100000.50, 150000"
    })
    public void BookingPaymentValidator_validateCash_AcceptsAmountsThatFitTheBalance(String amount, String balance) {
        // act + assert
        // El mínimo, el saldo exacto, un último abono menor al mínimo y un importe con centavos.
        Assertions
            .assertThatCode(() -> validator.validateCash(new BigDecimal(amount), new BigDecimal(balance)))
            .doesNotThrowAnyException();
    }

    @ParameterizedTest(name = "saldo {1}: cobrar {0} en efectivo se rechaza")
    @CsvSource({
        "99999, 150000",
        "150001, 150000",
        "69999, 70000",
        "100000.001, 150000"
    })
    public void BookingPaymentValidator_validateCash_RejectsAmountsOutsideTheBalanceOnTheAmountField(
        String amount,
        String balance
    ) {
        // act + assert
        // Por debajo del mínimo, por encima del saldo, menos que el último saldo menor y tres decimales.
        Assertions
            .assertThatThrownBy(() -> validator.validateCash(new BigDecimal(amount), new BigDecimal(balance)))
            .isInstanceOf(FieldException.class)
            .satisfies(error -> {
                FieldException rejected = (FieldException) error;
                Assertions
                    .assertThat(rejected.getStatusCode())
                    .isEqualTo(HttpStatus.BAD_REQUEST);
                Assertions
                    .assertThat(rejected.getFieldErrors())
                    .containsOnlyKeys("amount");
            });
    }

    @Test
    public void BookingPaymentValidator_validateCash_PaidReservationCannotBeChargedAgain() {
        // act + assert
        // Saldo cero: el conflicto indica que no queda nada por cobrar, no un importe mal escrito.
        Assertions
            .assertThatThrownBy(() -> validator.validateCash(new BigDecimal("100000"), BigDecimal.ZERO))
            .isInstanceOf(FieldException.class)
            .satisfies(error -> Assertions
                .assertThat(((FieldException) error).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT));
    }

    @ParameterizedTest(name = "abono Wompi de {0} con saldo {1}: aceptado = {2}")
    @CsvSource({
        "100000, 150000, true",
        "70000, 70000, true",
        "99999, 150000, false",
        "150001, 150000, false"
    })
    public void BookingPaymentValidator_validateWompiAmount_AdditionalPaymentFollowsTheCashRules(
        String amount,
        String balance,
        boolean accepted
    ) {
        // act + assert
        // El abono en línea sobre una reserva existente usa las mismas reglas que el efectivo.
        if (accepted) {
            Assertions
                .assertThatCode(() -> validator.validateWompiAmount(new BigDecimal(amount), new BigDecimal(balance), true))
                .doesNotThrowAnyException();
        } else {
            Assertions
                .assertThatThrownBy(() -> validator.validateWompiAmount(new BigDecimal(amount), new BigDecimal(balance), true))
                .isInstanceOf(FieldException.class)
                .satisfies(error -> Assertions
                    .assertThat(((FieldException) error).getFieldErrors())
                    .containsOnlyKeys("initialPayment.amount"));
        }
    }

    @Test
    public void BookingPaymentValidator_validateWompiAmount_FirstPaymentOfABookingKeepsTheFullMinimum() {
        // act + assert
        // Al reservar, el primer abono nunca baja de COP 100.000, aunque la estancia cueste poco más.
        Assertions
            .assertThatThrownBy(() -> validator.validateWompiAmount(
                new BigDecimal("70000"),
                new BigDecimal("120000"),
                false
            ))
            .isInstanceOf(FieldException.class);
        Assertions
            .assertThatCode(() -> validator.validateWompiAmount(new BigDecimal("100000"), new BigDecimal("120000"), false))
            .doesNotThrowAnyException();
    }

    @Test
    public void BookingPaymentValidator_validateWompiAmount_PaidReservationCannotOpenAnotherCheckout() {
        // act + assert
        Assertions
            .assertThatThrownBy(() -> validator.validateWompiAmount(new BigDecimal("100000"), BigDecimal.ZERO, true))
            .isInstanceOf(FieldException.class)
            .satisfies(error -> Assertions
                .assertThat(((FieldException) error).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT));
    }
}
