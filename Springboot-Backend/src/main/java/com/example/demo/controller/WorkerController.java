package com.example.demo.controller;


import com.example.demo.security.ResourceAccessService;
import com.example.demo.dto.response.FrontDeskBoardDTO.RoomToPrepareDTO;
import com.example.demo.dto.response.WorkerDTO;
import com.example.demo.dto.request.WorkerCreateRequestDTO;
import com.example.demo.dto.request.WorkerUpdateRequestDTO;
import com.example.demo.service.interfaces.WorkerService;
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
@RequestMapping("/workers")
public class WorkerController {
    private final ResourceAccessService access;

    private final WorkerService service;

    public WorkerController(
        WorkerService service,
        ResourceAccessService access
    ) {
        this.access = access;
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Listar trabajadores", description = "Devuelve los janitors y laborers ordenados por id; la contraseña no se envía.")
    public List<WorkerDTO> listWorkers() {
        return service.listWorkers();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consultar un trabajador", description = "Devuelve los datos visibles del trabajador; la contraseña no se envía.")
    public WorkerDTO readWorker(
            @Parameter(description = "Generated resource ID", example = "1") @PathVariable Integer id) {
        access.requireWorkerOrAdmin(id);
        return service.findDetail(id);
    }

    @PostMapping("")
    @Operation(
        summary = "Crear un trabajador",
        description = "El servidor genera el identificador. type es JANITOR o LABORER. La respuesta exitosa no tiene cuerpo."
    )
    public void createWorker(@Validated(OnCreate.class) @RequestBody WorkerCreateRequestDTO worker) {
        service.create(worker.toWorker());
    }

    @PutMapping("/{id}")
    @Operation(
        summary = "Actualizar un trabajador",
        description = "Reemplaza nombre, apellido, correo y tipo. El identificador de la ruta y la contraseña existente se conservan."
    )
    public void updateWorker(
        @Parameter(
            description = "Generated resource ID",
            example = "1"
        ) @PathVariable Integer id,
        @Valid @RequestBody WorkerUpdateRequestDTO worker
    ) {
        service.update(
            id,
            worker.toWorker()
        );
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Eliminar un trabajador", description = "Elimina el registro. La respuesta exitosa no tiene cuerpo.")
    public void deleteWorker(
            @Parameter(description = "Generated resource ID", example = "1") @PathVariable Integer id) {
        service.delete(id);
    }


    @GetMapping("/{id}/rooms")
    @Operation(
        summary = "Habitaciones del trabajador",
        description = "Un JANITOR recibe las habitaciones activas en limpieza y un LABORER las que están en mantenimiento. Las que esperan una llegada de hoy van primero."
    )
    public List<RoomToPrepareDTO> listWorkerRooms(
            @Parameter(
                description = "Generated resource ID",
                example = "1"
            ) @PathVariable Integer id) {
        access.requireWorkerOrAdmin(id);
        return service.listRooms(id);
    }
}
