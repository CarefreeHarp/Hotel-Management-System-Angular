package com.example.demo.service.interfaces;

import com.example.demo.dto.response.RoomDetailDTO;
import com.example.demo.dto.response.RoomListDTO;
import com.example.demo.entities.Room;
import java.util.List;

/**
 * Contrato de negocio. Los controladores REST no acceden a repositorios.
 * Hacia la pantalla salen DTO. Las entidades solo se usan dentro del backend.
 */
public interface RoomService {
    List<RoomListDTO> listRooms();

    RoomDetailDTO findDetail(int roomId);

    Room findById(int roomId);

    Room findByNumber(int number);

    void create(Room room);

    void update(int roomId, Room room);

    void activate(int roomId);

    void deactivate(int roomId);

    /** Termina la limpieza o el mantenimiento. Vuelve a OCCUPIED si tiene un huésped alojado. */
    void markReady(int roomId);
}
