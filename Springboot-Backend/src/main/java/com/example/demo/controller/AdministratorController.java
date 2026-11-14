package com.example.demo.controller;


import com.example.demo.dto.response.AdministratorDTO;
import com.example.demo.dto.response.AdministratorListDTO;
import com.example.demo.dto.request.AdministratorCreateRequestDTO;
import com.example.demo.dto.request.AdministratorUpdateRequestDTO;
import com.example.demo.service.interfaces.AdministratorService;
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
@RequestMapping("/administrators")
public class AdministratorController {

    private final AdministratorService service;

    public AdministratorController(AdministratorService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Listar administradores", description = "Devuelve las filas de la tabla: id, nombre, correo y cuántos operarios tiene a cargo.")
    public List<AdministratorListDTO> listAdministrators() {
        return service.listAdministrators();
    }

    @GetMapping("/options")
    @Operation(summary = "Opciones de administradores", description = "Id, nombre y correo, para el selector del formulario de operarios.")
    public List<AdministratorDTO> listAdministratorOptions() {
        return service.listOptions();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consultar un administrador", description = "Devuelve el id, el nombre y el correo; la contraseña no se envía.")
    public AdministratorDTO readAdministrator(
            @Parameter(description = "Generated resource ID", example = "1") @PathVariable Integer id) {
        return service.findDetail(id);
    }

    @PostMapping("")
    @Operation(
        summary = "Crear un administrador",
        description = "El servidor genera el identificador. La respuesta exitosa no tiene cuerpo."
    )
    public void createAdministrator(@Validated(OnCreate.class) @RequestBody AdministratorCreateRequestDTO administrator) {
        service.create(administrator.toAdministrator());
    }

    @PutMapping("/{id}")
    @Operation(
        summary = "Actualizar un administrador",
        description = "Reemplaza los campos editables. El identificador de la ruta se mantiene. Se conserva la contraseña existente; el campo password solo se utiliza al crear el registro."
    )
    public void updateAdministrator(
        @Parameter(
            description = "Generated resource ID",
            example = "1"
        ) @PathVariable Integer id,
        @Valid @RequestBody AdministratorUpdateRequestDTO administrator
    ) {
        service.update(
            id,
            administrator.toAdministrator()
        );
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Eliminar un administrador", description = "Elimina el registro. La respuesta exitosa no tiene cuerpo.")
    public void deleteAdministrator(
            @Parameter(description = "Generated resource ID", example = "1") @PathVariable Integer id) {
        service.delete(id);
    }

}
