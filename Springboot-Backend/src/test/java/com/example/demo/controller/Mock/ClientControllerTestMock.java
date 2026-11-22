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
import com.example.demo.dto.request.ClientCreateRequestDTO;
import com.example.demo.dto.request.ClientUpdateRequestDTO;
import com.example.demo.dto.response.ClientDetailDTO;
import com.example.demo.dto.response.ClientListDTO;
import com.example.demo.entities.Client;
import com.example.demo.service.interfaces.ClientService;
import com.example.demo.security.ResourceAccessService;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * Pruebas de lecturas del controlador, conversión de solicitudes y eliminación con un servicio aislado.
 * No arrancan Spring ni usan una base de datos. No verifican rutas HTTP, serialización JSON
 * ni validaciones de Spring MVC. El servicio de escritura mantiene únicamente datos locales.
 */
@ExtendWith(MockitoExtension.class)
class ClientControllerTestMock {
    @Mock
    private ClientService service;

    @Mock
    private ResourceAccessService access;

    // Mockito inyecta tanto el servicio de clientes como la comprobación de acceso simulada.
    @InjectMocks
    private ClientController controller;

    /** Comprueba que listar devuelve los clientes entregados por el servicio, en el mismo orden. */
    @Test
    void listClients_ReturnsClientsFromService() {
        // arrange
        ClientListDTO ana = new ClientListDTO(
            10,
            "Ana",
            "Gomez",
            "1000000001",
            "ana@test.com",
            "3000000001",
            true
        );
        ClientListDTO luis = new ClientListDTO(
            20,
            "Luis",
            "Perez",
            "1000000002",
            "luis@test.com",
            "3000000002",
            false
        );
        when(service.listClients()).thenReturn(List.of(
            ana,
            luis
        ));

        // act
        List<ClientListDTO> result = controller.listClients();

        // assert
        assertThat(result).containsExactly(
            ana,
            luis
        );
    }

    /** Comprueba que consulta el identificador solicitado y devuelve el detalle del servicio. */
    @Test
    void readClient_ReturnsDetailForRequestedId() {
        // arrange
        ClientDetailDTO detail = new ClientDetailDTO(
            10,
            "Ana",
            "Gomez",
            "1000000001",
            "3000000001",
            "ana@test.com",
            null,
            12,
            25,
            "CO"
        );
        when(service.findDetail(10)).thenReturn(detail);

        // act
        ClientDetailDTO result = controller.readClient(10);

        // assert
        assertThat(result).isSameAs(detail);
    }

    /** Comprueba los campos que el DTO entrega a la entidad de registro. */
    @Test
    void createClientRequest_toClient_MapsRegistrationFields() {
        // arrange
        ClientCreateRequestDTO input = new ClientCreateRequestDTO(
            "Ana",
            "Gomez",
            "1000000001",
            "3000000001",
            "ana@test.com",
            null,
            "test-password",
            2,
            29,
            "CO"
        );
        InMemoryClientService isolatedService = new InMemoryClientService();
        ClientController isolatedController = new ClientController(
            isolatedService,
            access
        );

        // act
        isolatedController.createClient(input);
        Client result = isolatedService.created;

        // assert
        assertThat(result).isNotNull();
        assertThat(result.getName()).isEqualTo("Ana");
        assertThat(result.getNationalId()).isEqualTo("1000000001");
        assertThat(result.getPassword()).isEqualTo("test-password");
        // El cumpleaños opcional del registro llega al servicio, que lo guarda en la cuenta.
        assertThat(result.getBirthdayMonth()).isEqualTo(2);
        assertThat(result.getBirthdayDay()).isEqualTo(29);
        // El país de origen llega tal cual; el servicio lo valida y lo normaliza.
        assertThat(result.getCountryCode()).isEqualTo("CO");
    }

    /** Comprueba que editar no introduce contraseña ni identificador en la entidad. */
    @Test
    void updateClientRequest_toClient_MapsEditableFields() {
        // arrange
        ClientUpdateRequestDTO input = new ClientUpdateRequestDTO(
            "Ana",
            "Gomez",
            "1000000001",
            "3000000001",
            "ana@test.com",
            null,
            null,
            null,
            null
        );
        InMemoryClientService isolatedService = new InMemoryClientService();
        ClientController isolatedController = new ClientController(
            isolatedService,
            access
        );

        // act
        isolatedController.updateClient(
            10,
            input
        );
        Client result = isolatedService.updated;

        // assert
        assertThat(result).isNotNull();
        assertThat(result.getEmail()).isEqualTo("ana@test.com");
        assertThat(result.getPassword()).isNull();
        assertThat(result.getClientId()).isNull();
    }

    /** Comprueba la eliminación sobre el estado del servicio aislado. */
    @Test
    void deleteClient_DeletesOnlyRequestedClient() {
        // arrange
        InMemoryClientService isolatedService = new InMemoryClientService();
        ClientController isolatedController = new ClientController(
            isolatedService,
            access
        );

        // act
        isolatedController.deleteClient(10);

        // assert
        assertThat(isolatedService.clientIds).containsExactly(20);
    }

    /** Mantiene en memoria los resultados de las operaciones de escritura. */
    private static class InMemoryClientService implements ClientService {
        private final List<Integer> clientIds = new ArrayList<>(List.of(
            10,
            20
        ));
        private Client created;
        private Client updated;

        @Override public void deleteProfile(Integer clientId) { clientIds.remove(clientId); }
        @Override public List<ClientListDTO> listClients() { throw new UnsupportedOperationException(); }
        @Override public ClientDetailDTO findDetail(Integer clientId) { throw new UnsupportedOperationException(); }
        @Override public Client findById(Integer clientId) { throw new UnsupportedOperationException(); }
        @Override public void register(Client client) { created = client; }
        @Override public void updateProfile(
            Integer clientId,
            Client client
        ) { if (clientIds.contains(clientId)) updated = client; }

    }
}
