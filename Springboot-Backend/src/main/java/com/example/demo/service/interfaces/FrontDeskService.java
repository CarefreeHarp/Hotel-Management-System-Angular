package com.example.demo.service.interfaces;

import com.example.demo.dto.FrontDeskBoard;
import com.example.demo.dto.FrontDeskBoard.RoomToPrepare;
import com.example.demo.entities.enums.RoomStatus;
import java.util.List;

public interface FrontDeskService {
    /** Arma el tablero del día: llegadas, alojados, salidas pendientes y habitaciones por preparar. */
    FrontDeskBoard readBoard();

    /** Habitaciones por preparar de un solo estado (CLEANING o MAINTENANCE), en el mismo orden que el tablero. */
    List<RoomToPrepare> readRooms(RoomStatus status);
}
