package com.example.demo.service;


import com.example.demo.dto.response.FrontDeskBoardDTO.RoomToPrepareDTO;
import com.example.demo.dto.response.WorkerDTO;
import com.example.demo.entities.Worker;
import com.example.demo.exception.FieldException;
import com.example.demo.repository.AdministratorRepository;
import com.example.demo.repository.OperatorRepository;
import com.example.demo.repository.WorkerRepository;
import com.example.demo.service.interfaces.FrontDeskService;
import com.example.demo.service.interfaces.WorkerService;
import java.util.List;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * CRUD de trabajadores y lecturas de su portal. Las habitaciones salen de la misma lista
 * que el tablero del operario, filtrada por el estado que corresponde al tipo de trabajador.
 */
@Service
@Transactional
public class WorkerServiceImpl implements WorkerService {

    private final WorkerRepository workerRepository;
    private final PasswordEncoder passwords;
    private final RoleService roles;
    private final AdministratorRepository administratorRepository;
    private final OperatorRepository operatorRepository;
    private final FrontDeskService frontDeskService;

    public WorkerServiceImpl(
        WorkerRepository workerRepository,
        AdministratorRepository administratorRepository,
        OperatorRepository operatorRepository,
        FrontDeskService frontDeskService,
        PasswordEncoder passwords
    , RoleService roles) {
        this.workerRepository = workerRepository;
        this.administratorRepository = administratorRepository;
        this.operatorRepository = operatorRepository;
        this.frontDeskService = frontDeskService;
        this.passwords = passwords;
        this.roles = roles;
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkerDTO> listWorkers() {
        return workerRepository
            .findAllByOrderByWorkerIdAsc()
            .stream()
            .map(WorkerDTO::fromWorker)
            .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public WorkerDTO findDetail(Integer workerId) {
        return WorkerDTO.fromWorker(findById(workerId));
    }

    @Override
    public void create(Worker worker) {
        worker.setWorkerId(null);
        checkEmailIsFree(worker.getEmail(), null);
        roles.checkEmailAvailable(
            worker.getEmail(),
            null
        );
        worker.setPassword(passwords.encode(worker.getPassword()));
        worker.setUser(roles.createUser(worker.getEmail(), worker.getPassword(), worker
            .getType()
            .name()));
        workerRepository.save(worker);
    }

    @Override
    public void update(Integer workerId, Worker worker) {
        Worker registeredWorker = findById(workerId);
        checkEmailIsFree(worker.getEmail(), registeredWorker.getWorkerId());
        // Se conserva el id para que save() actualice la fila existente, y la contraseña porque el CRUD no la modifica.
        worker.setWorkerId(registeredWorker.getWorkerId());
        roles.checkEmailAvailable(
            worker.getEmail(),
            registeredWorker
                .getUser()
                .getId()
        );
        worker.setPassword(registeredWorker.getPassword());
        worker.setUser(registeredWorker.getUser());
        worker
            .getUser()
            .setEmail(worker.getEmail());
        roles.changeWorkerRole(worker.getUser(), worker
            .getType()
            .name());
        workerRepository.save(worker);
    }

    @Override
    public void delete(Integer workerId) {
        Worker worker = findById(workerId);
        workerRepository.delete(worker);
        roles.removeProfile(worker.getUser(), worker
            .getType()
            .name());
    }


    @Override
    @Transactional(readOnly = true)
    public List<RoomToPrepareDTO> listRooms(Integer workerId) {
        return frontDeskService.readRooms(findById(workerId)
            .getType()
            .getRoomStatus());
    }

    private Worker findById(Integer workerId) {
        return workerRepository
            .findById(workerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Worker not found."));
    }

    /**
     * Un correo solo puede ser de una cuenta del staff: se busca en trabajadores (sin
     * contar al que se edita), en administradores y en operarios.
     */
    private void checkEmailIsFree(String email, Integer workerId) {
        String normalizedEmail = email == null ? "" : email.trim();
        Worker sameRole = workerRepository
            .findByEmailIgnoreCase(normalizedEmail)
            .orElse(null);
        boolean usedBySameRole = sameRole != null && !sameRole
            .getWorkerId()
            .equals(workerId);
        boolean usedByOtherRole = administratorRepository
            .findByEmailIgnoreCase(normalizedEmail)
            .isPresent()
                || operatorRepository
                    .findByEmailIgnoreCase(normalizedEmail)
                    .isPresent();
        if (usedBySameRole || usedByOtherRole) {
            throw new FieldException(HttpStatus.CONFLICT, "email", "Another staff account already uses this email.");
        }
    }
}
