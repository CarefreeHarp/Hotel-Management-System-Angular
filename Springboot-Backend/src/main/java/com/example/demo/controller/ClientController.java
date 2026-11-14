package com.example.demo.controller;


import com.example.demo.security.ResourceAccessService;
import com.example.demo.dto.response.ClientDetailDTO;
import com.example.demo.dto.response.ClientListDTO;
import com.example.demo.dto.request.ClientCreateRequestDTO;
import com.example.demo.dto.request.ClientUpdateRequestDTO;
import com.example.demo.service.interfaces.ClientService;
import com.example.demo.validation.OnCreate;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clients")
public class ClientController {
    private final ResourceAccessService access;

    private final ClientService service;

    public ClientController(
        ClientService service,
        ResourceAccessService access
    ) {
        this.access = access;
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Listar clientes", description = "Devuelve las filas de la tabla con solo las columnas que se muestran (sin foto ni contraseña).")
    public List<ClientListDTO> listClients() {
        return service.listClients();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consultar un cliente", description = "Devuelve todos los atributos del cliente menos la contraseña.")
    public ClientDetailDTO readClient(
            @Parameter(description = "Generated resource ID", example = "1") @PathVariable Integer id) {
        access.requireClientOrStaff(id);
        return service.findDetail(id);
    }

    @PostMapping("")
    @Operation(
        summary = "Crear un cliente",
        description = "El servidor genera el identificador. La respuesta exitosa no tiene cuerpo."
    )
    public void createClient(@Validated(OnCreate.class) @RequestBody ClientCreateRequestDTO client) {
        service.register(client.toClient());
    }

    @PutMapping("/{id}")
    @Operation(
        summary = "Actualizar un cliente",
        description = "Reemplaza los campos editables. El identificador de la ruta se mantiene. Se conserva la contraseña existente; el campo password solo se utiliza al crear el registro."
    )
    public void updateClient(
        @Parameter(
            description = "Generated resource ID",
            example = "1"
        ) @PathVariable Integer id,
        @Valid @RequestBody ClientUpdateRequestDTO client
    ) {
        access.requireClientOrStaff(id);
        service.updateProfile(
            id,
            client.toClient()
        );
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Eliminar un cliente", description = "Elimina el registro. No se permite si el cliente tiene reservas. La respuesta exitosa no tiene cuerpo.")
    public void deleteClient(
            @Parameter(description = "Generated resource ID", example = "1") @PathVariable Integer id) {
        access.requireClientOrStaff(id);
        service.deleteProfile(id);
    }

}
