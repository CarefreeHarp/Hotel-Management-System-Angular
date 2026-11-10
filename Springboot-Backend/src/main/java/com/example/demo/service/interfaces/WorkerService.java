package com.example.demo.service.interfaces;

import com.example.demo.dto.FrontDeskBoard.RoomToPrepare;
import com.example.demo.dto.WorkerDTO;
import com.example.demo.entities.Worker;
import java.util.List;

/** CRUD de trabajadores para el administrador y portal de los trabajadores de limpieza y mantenimiento. */
public interface WorkerService {
    List<WorkerDTO> listWorkers();

    WorkerDTO findDetail(Integer workerId);

    void create(Worker worker);

    void update(Integer workerId, Worker worker);

    void delete(Integer workerId);

    WorkerDTO login(String email, String password);

    /** Habitaciones que el trabajador debe atender: limpieza para JANITOR y mantenimiento para LABORER. */
    List<RoomToPrepare> listRooms(Integer workerId);
}
