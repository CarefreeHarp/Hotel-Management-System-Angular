package com.example.demo.service.Mock;

import com.example.demo.entities.Reservation;
import com.example.demo.entities.Service;
import com.example.demo.entities.enums.ActivationStatus;
import com.example.demo.exception.FieldException;
import com.example.demo.repository.ServiceRepository;
import com.example.demo.service.ReservationRules;
import com.example.demo.service.TimeService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * U03, selección de servicios: qué servicios se pueden contratar según ReservationRules. El reloj del
 * hotel queda fijo en el 15/06/2026.
 */
@ExtendWith(MockitoExtension.class)
public class ReservationRulesTestMock {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 15);

    @Mock
    private ServiceRepository serviceRepository;

    @Spy
    private TimeService timeService = new TimeService(event -> { });

    @InjectMocks
    private ReservationRules rules;

    @BeforeEach
    public void setUp() {
        Mockito
            .lenient()
            .doReturn(TODAY.atTime(10, 0))
            .when(timeService)
            .getCurrentDateTime();
    }

    // ---------- U03. Servicios contratables ----------

    @Test
    public void ReservationRules_serviceIds_ServiceSentTwiceCountsOnce() {
        // arrange
        Reservation input = Reservation
            .builder()
                .services(List.of(serviceReference(4), serviceReference(4), serviceReference(7)))
                .build();

        // act
        List<Integer> ids = rules.serviceIds(input);

        // assert
        // Un doble clic en Angular no debe generar dos cargos del mismo servicio.
        Assertions
            .assertThat(ids)
            .containsExactly(4, 7);
    }

    @Test
    public void ReservationRules_selectedServices_InactiveServiceIsRejectedForANewBooking() {
        // arrange
        Mockito
            .when(serviceRepository.findById(4))
            .thenReturn(Optional.of(service(4, ActivationStatus.INACTIVE)));

        // act + assert
        Assertions
            .assertThatThrownBy(() -> rules.selectedServices(List.of(4)))
            .isInstanceOf(FieldException.class)
            .satisfies(error -> Assertions
                .assertThat(((FieldException) error).getFieldErrors())
                .containsOnlyKeys("services"));
    }

    @Test
    public void ReservationRules_resolveServices_InactiveServiceAlreadyContractedIsKeptOnEdit() {
        // arrange
        // El servicio salió del catálogo después de contratarlo: editar la reserva no debe obligar a quitarlo.
        Service retired = service(4, ActivationStatus.INACTIVE);
        Mockito
            .when(serviceRepository.findById(4))
            .thenReturn(Optional.of(retired));

        // act
        List<Service> selected = rules.resolveServices(List.of(4), Set.of(4));

        // assert
        Assertions
            .assertThat(selected)
            .containsExactly(retired);
    }

    private static Service serviceReference(Integer id) {
        return Service
            .builder()
                .serviceId(id)
                .build();
    }

    private static Service service(Integer id, ActivationStatus status) {
        return Service
            .builder()
                .serviceId(id)
                .name("Spa " + id)
                .price(new BigDecimal("50000.00"))
                .activationStatus(status)
                .build();
    }
}
