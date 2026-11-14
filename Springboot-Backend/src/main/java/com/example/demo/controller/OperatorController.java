package com.example.demo.controller;


import com.example.demo.security.ResourceAccessService;
import com.example.demo.dto.response.OperatorDTO;
import com.example.demo.dto.request.OperatorCreateRequestDTO;
import com.example.demo.dto.request.OperatorUpdateRequestDTO;
import com.example.demo.service.interfaces.OperatorService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/operators")
public class OperatorController {
    private final ResourceAccessService access;

    private final OperatorService service;

    public OperatorController(
        OperatorService service,
        ResourceAccessService access
    ) {
        this.access = access;
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Listar operadores", description = "Devuelve las filas de la tabla; del administrador a cargo solo llegan su id y su nombre.")
    public List<OperatorDTO> listOperators(
            @Parameter(description = "Optional administrator ID to filter assigned operators", example = "1") @RequestParam(required = false) Integer adminId) {
        return adminId == null ? service.listOperators() : service.listByAdministrator(adminId);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consultar un operador", description = "Devuelve los datos visibles del operador; la contraseña no se envía.")
    public OperatorDTO readOperator(
            @Parameter(description = "Generated resource ID", example = "1") @PathVariable Integer id) {
        access.requireOperatorOrAdmin(id);
        return service.findDetail(id);
    }

    @PostMapping("")
    @Operation(
        summary = "Crear un operador",
        description = "El servidor genera el identificador. La respuesta exitosa no tiene cuerpo."
    )
    public void createOperator(@Validated(OnCreate.class) @RequestBody OperatorCreateRequestDTO operator) {
        service.create(
            operator.toOperator(),
            operator
                .admin()
                .adminId()
        );
    }

    @PutMapping("/{id}")
    @Operation(
        summary = "Actualizar un operador",
        description = "Reemplaza los campos editables. El identificador de la ruta se mantiene. Se conserva la contraseña existente; el campo password solo se utiliza al crear el registro. admin.adminId debe corresponder a un administrador existente."
    )
    public void updateOperator(
        @Parameter(
            description = "Generated resource ID",
            example = "1"
        ) @PathVariable Integer id,
        @Valid @RequestBody OperatorUpdateRequestDTO operator
    ) {
        service.update(
            id,
            operator.toOperator(),
            operator
                .admin()
                .adminId()
        );
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Eliminar un operador", description = "Elimina el registro. La respuesta exitosa no tiene cuerpo.")
    public void deleteOperator(
            @Parameter(description = "Generated resource ID", example = "1") @PathVariable Integer id) {
        service.delete(id);
    }

}
