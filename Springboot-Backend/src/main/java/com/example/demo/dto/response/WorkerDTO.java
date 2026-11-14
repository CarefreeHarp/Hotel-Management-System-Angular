package com.example.demo.dto.response;

import com.example.demo.entities.Worker;
import com.example.demo.entities.enums.WorkerType;

/** Datos visibles de un trabajador. La contraseña no se envía. */
public record WorkerDTO(
    Integer workerId,
    String name,
    String lastName,
    String email,
    WorkerType type
) {

    public static WorkerDTO fromWorker(Worker worker) {
        return new WorkerDTO(
            worker.getWorkerId(),
            worker.getName(),
            worker.getLastName(),
            worker.getEmail(),
            worker.getType()
        );
    }
}
