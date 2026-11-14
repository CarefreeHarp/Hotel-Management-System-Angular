package com.example.demo.service;

import com.example.demo.entities.enums.ActivationStatus;
import com.example.demo.repository.AdministratorRepository;
import com.example.demo.repository.ClientRepository;
import com.example.demo.repository.OperatorRepository;
import com.example.demo.repository.ReservationRepository;
import com.example.demo.repository.RoomRepository;
import com.example.demo.repository.RoomTypeRepository;
import com.example.demo.repository.ServiceRepository;
import com.example.demo.repository.WorkerRepository;
import com.example.demo.service.interfaces.PanelService;
import com.example.demo.dto.response.PanelCountsDTO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Totales del panel de administración. count() hace un SELECT COUNT(*) en la base
 * de datos, así el panel no tiene que descargar todos los registros para contarlos.
 */
@Service
@Transactional(readOnly = true)
public class PanelServiceImpl implements PanelService {

    private final ServiceRepository serviceRepository;

    private final RoomTypeRepository roomTypeRepository;

    private final RoomRepository roomRepository;

    private final ClientRepository clientRepository;

    private final AdministratorRepository administratorRepository;

    private final OperatorRepository operatorRepository;

    private final ReservationRepository reservationRepository;

    private final WorkerRepository workerRepository;

    public PanelServiceImpl(ServiceRepository serviceRepository, RoomTypeRepository roomTypeRepository,
            RoomRepository roomRepository, ClientRepository clientRepository,
            AdministratorRepository administratorRepository, OperatorRepository operatorRepository,
            ReservationRepository reservationRepository, WorkerRepository workerRepository) {
        this.workerRepository = workerRepository;
        this.serviceRepository = serviceRepository;
        this.roomTypeRepository = roomTypeRepository;
        this.roomRepository = roomRepository;
        this.clientRepository = clientRepository;
        this.administratorRepository = administratorRepository;
        this.operatorRepository = operatorRepository;
        this.reservationRepository = reservationRepository;
    }

    @Override
    public PanelCountsDTO countRecords() {
        // Los servicios y habitaciones desactivados no se cuentan en el panel.
        return new PanelCountsDTO(
            serviceRepository.countByActivationStatus(ActivationStatus.ACTIVE),
            roomTypeRepository.count(),
            roomRepository.countByActivationStatus(ActivationStatus.ACTIVE),
            clientRepository.count(),
            administratorRepository.count(),
            operatorRepository.count(),
            workerRepository.count(),
            reservationRepository.count()
        );
    }

}
