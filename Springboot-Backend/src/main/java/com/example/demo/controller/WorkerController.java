package com.example.demo.controller;

import com.example.demo.dto.FrontDeskBoard.RoomToPrepare;
import com.example.demo.dto.WorkerDTO;
import com.example.demo.entities.Worker;
import com.example.demo.service.interfaces.WorkerService;
import com.example.demo.validation.OnCreate;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.CrossOrigin;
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
@RequestMapping("/workers")
@CrossOrigin("http://localhost:4200")
public class WorkerController {

    private final WorkerService service;

    public WorkerController(WorkerService service) {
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
        return service.findDetail(id);
    }

    @PostMapping("")
    @Operation(summary = "Crear un trabajador", description = "El servidor genera el identificador. type es JANITOR o LABORER. La respuesta exitosa no tiene cuerpo.")
    public void createWorker(@Validated(OnCreate.class) @RequestBody Worker worker) {
        service.create(worker);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Actualizar un trabajador", description = "Reemplaza nombre, apellido, correo y tipo. El identificador de la ruta y la contraseña existente se conservan.")
    public void updateWorker(
            @Parameter(description = "Generated resource ID", example = "1") @PathVariable Integer id,
            @Valid @RequestBody Worker worker) {
        service.update(id, worker);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Eliminar un trabajador", description = "Elimina el registro. La respuesta exitosa no tiene cuerpo.")
    public void deleteWorker(
            @Parameter(description = "Generated resource ID", example = "1") @PathVariable Integer id) {
        service.delete(id);
    }

    @GetMapping("/login")
    @Operation(summary = "Iniciar sesión como trabajador", description = "Recibe el correo y la contraseña como parámetros de la URL (?email=&password=) y devuelve el trabajador con su tipo (JANITOR o LABORER).")
    public WorkerDTO loginWorker(@RequestParam @NotBlank(message = "Enter your email address.") String email,
            @RequestParam @NotBlank(message = "Enter your password.") String password) {
        return service.login(email, password);
    }

    @GetMapping("/{id}/rooms")
    @Operation(summary = "Habitaciones del trabajador", description = "Un JANITOR recibe las habitaciones activas en limpieza y un LABORER las que están en mantenimiento. Las que esperan una llegada de hoy van primero.")
    public List<RoomToPrepare> listWorkerRooms(
            @Parameter(description = "Generated resource ID", example = "1") @PathVariable Integer id) {
        return service.listRooms(id);
    }
}
