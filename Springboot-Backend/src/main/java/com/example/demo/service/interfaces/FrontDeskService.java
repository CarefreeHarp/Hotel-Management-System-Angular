package com.example.demo.service.interfaces;

import com.example.demo.dto.response.FrontDeskBoardDTO;
import com.example.demo.dto.response.FrontDeskBoardDTO.RoomToPrepareDTO;
import com.example.demo.entities.enums.RoomStatus;
import java.util.List;

public interface FrontDeskService {
    /** Arma el tablero del día: llegadas, alojados, salidas pendientes y habitaciones por preparar. */
    FrontDeskBoardDTO readBoard();

    /** Habitaciones por preparar de un solo estado (CLEANING o MAINTENANCE), en el mismo orden que el tablero. */
    List<RoomToPrepareDTO> readRooms(RoomStatus status);
}
