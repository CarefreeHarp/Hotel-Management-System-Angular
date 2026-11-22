package com.example.demo.service;

import com.example.demo.dto.response.RoomTypeDetailDTO;
import com.example.demo.dto.response.RoomTypeListDTO;
import com.example.demo.dto.response.RoomTypeOptionDTO;
import com.example.demo.entities.RoomType;
import com.example.demo.repository.RoomTypeRepository;
import com.example.demo.service.interfaces.RoomTypeService;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Lectura y edición comercial del catálogo fijo de tipos. */
@Service
@Transactional
public class RoomTypeServiceImpl implements RoomTypeService {

    private final RoomTypeRepository roomTypeRepository;

    public RoomTypeServiceImpl(RoomTypeRepository roomTypeRepository) {
        this.roomTypeRepository = roomTypeRepository;
    }

    @Override
    public List<RoomTypeListDTO> listTypes() {
        return roomTypeRepository.findAllForList();
    }

    @Override
    public List<RoomTypeOptionDTO> listOptions() {
        return roomTypeRepository.findAllForOptions();
    }

    @Override
    public RoomTypeDetailDTO findDetail(int roomTypeId) {
        return RoomTypeDetailDTO.fromRoomType(findById(roomTypeId));
    }

    @Override
    public RoomType findByName(String name) {
        return roomTypeRepository
            .findByNameIgnoreCase(name)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Room type not found."));
    }

    @Override
    public RoomType findById(int roomTypeId) {
        return roomTypeRepository
            .findById(roomTypeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Room type not found."));
    }

    @Override
    public void update(
        int roomTypeId,
        RoomType roomType
    ) {
        RoomType registered = findById(roomTypeId);
        normalizePhotos(roomType);
        // La actualización comercial conserva la capacidad y el equipamiento del plano.
        registered.setDescription(roomType.getDescription());
        registered.setNightlyPrice(roomType.getNightlyPrice());
        registered.setMainPhoto(roomType.getMainPhoto());
        registered.setSecondaryPhotos(roomType.getSecondaryPhotos());
    }

    /** Limpia URLs vacías para mantener una galería válida por cada tipo de habitación. */
    private void normalizePhotos(RoomType roomType) {
        if (roomType.getMainPhoto() != null) {
            roomType.setMainPhoto(roomType
                .getMainPhoto()
                .trim());
        }

        if (roomType.getSecondaryPhotos() != null) {
            // removeIf retira las fotos vacías de la colección sin modificarla durante un for.
            roomType
                .getSecondaryPhotos()
                .removeIf(photo -> photo == null || photo.isBlank());
        } else {
            roomType.setSecondaryPhotos(new ArrayList<>());
        }
    }
}
