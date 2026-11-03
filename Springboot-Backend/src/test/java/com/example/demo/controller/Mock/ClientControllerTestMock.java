/*
 * Cómo ejecutar estas cinco pruebas:
 * 1. Abre una terminal en la carpeta Springboot-Backend.
 * 2. Ejecuta en PowerShell:
 *    .\mvnw.cmd "-Dtest=ClientControllerTestMock" test
 * 3. Revisa al final de la terminal: Tests run: 5, Failures: 0, Errors: 0
 *    y BUILD SUCCESS si todas las pruebas pasan.
 * El resumen también queda en:
 * target/surefire-reports/com.example.demo.controller.Mock.ClientControllerTestMock.txt
 */
package com.example.demo.controller.Mock;

import com.example.demo.controller.ClientController;
import com.example.demo.dto.ClientDetailDTO;
import com.example.demo.dto.ClientListDTO;
import com.example.demo.entities.Client;
import com.example.demo.service.interfaces.ClientService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * Cinco pruebas unitarias del controlador real con ClientService simulado.
 * No arrancan Spring ni usan una base de datos. Comprueban las respuestas y
 * la delegación de las cinco operaciones CRUD al servicio correspondiente.
 * No verifican rutas HTTP, serialización JSON ni validaciones de Spring MVC.
 */
@ExtendWith(MockitoExtension.class)
class ClientControllerTestMock {
    @Mock
    private ClientService service;

    // Mockito construye el controlador e inyecta el servicio simulado.
    @InjectMocks
    private ClientController controller;

    /** Comprueba que listar devuelve los clientes entregados por el servicio, en el mismo orden. */
    @Test
    void listClients_ReturnsClientsFromService() {
        ClientListDTO ana = new ClientListDTO(10, "Ana", "Gomez", "1000000001",
                "ana@test.com", "3000000001", true);
        ClientListDTO luis = new ClientListDTO(20, "Luis", "Perez", "1000000002",
                "luis@test.com", "3000000002", false);
        when(service.listClients()).thenReturn(List.of(ana, luis));

        List<ClientListDTO> result = controller.listClients();

        assertThat(result).containsExactly(ana, luis);
        verify(service).listClients();
        verifyNoMoreInteractions(service);
    }

    /** Comprueba que consulta el identificador solicitado y devuelve el detalle del servicio. */
    @Test
    void readClient_ReturnsDetailForRequestedId() {
        ClientDetailDTO detail = new ClientDetailDTO(10, "Ana", "Gomez", "1000000001",
                "3000000001", "ana@test.com", null);
        when(service.findDetail(10)).thenReturn(detail);

        ClientDetailDTO result = controller.readClient(10);

        assertThat(result).isSameAs(detail);
        verify(service).findDetail(10);
        verifyNoMoreInteractions(service);
    }

    /** Comprueba que crear envía exactamente el cliente recibido a register una sola vez. */
    @Test
    void createClient_DelegatesRegistrationWithReceivedClient() {
        Client input = clientInput();

        controller.createClient(input);

        // Como el método no devuelve datos, comprobamos la operación encargada al servicio.
        verify(service).register(same(input));
        verifyNoMoreInteractions(service);
    }

    /**
     * Comprueba que actualizar transmite el id de la ruta y el cliente recibido.
     * El id del cuerpo es distinto para detectar si el controlador usa el incorrecto.
     */
    @Test
    void updateClient_DelegatesWithPathIdAndReceivedClient() {
        Client input = clientInput();
        input.setClientId(99);

        controller.updateClient(10, input);

        verify(service).updateProfile(eq(10), same(input));
        verifyNoMoreInteractions(service);
    }

    /** Comprueba que eliminar solicita deleteProfile una sola vez con el id indicado. */
    @Test
    void deleteClient_DelegatesDeletionForRequestedId() {
        controller.deleteClient(10);

        verify(service).deleteProfile(10);
        verifyNoMoreInteractions(service);
    }

    private Client clientInput() {
        return Client.builder().name("Ana").lastName("Gomez").nationalId("1000000001")
                .phone("3000000001").email("ana@test.com").password("test-password").build();
    }
}
