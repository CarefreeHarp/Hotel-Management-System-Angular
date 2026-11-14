package com.example.demo;

import com.example.demo.entities.Room;
import com.example.demo.entities.RoomType;
import com.example.demo.entities.enums.ActivationStatus;
import com.example.demo.entities.enums.RoomStatus;
import com.example.demo.repository.RoomRepository;
import com.example.demo.repository.RoomTypeRepository;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("test")
@Transactional
public class DataLoaderTest implements CommandLineRunner {

    private final RoomTypeRepository roomTypeRepository;
    private final RoomRepository roomRepository;

    public DataLoaderTest(RoomTypeRepository roomTypeRepository, RoomRepository roomRepository) {
        this.roomTypeRepository = roomTypeRepository;
        this.roomRepository = roomRepository;
    }

    @Override
    public void run(String... args) {
        RoomType roomType = roomTypeRepository.save(RoomType
            .builder()
                .name("Standard E2E")
                .description("Room type for the overlapping reservations use case.")
                .nightlyPrice(new BigDecimal("250000.00"))
                .maxCapacity(2)
                .mainPhoto("http://localhost:4200/images/landing-page/hero_lobby-640.webp")
                .build());

        saveRoom(901, 1, RoomStatus.AVAILABLE, roomType);
        saveRoom(902, 1, RoomStatus.AVAILABLE, roomType);
    }

    private void saveRoom(Integer number, Integer floor, RoomStatus status, RoomType roomType) {
        roomRepository.save(Room
            .builder()
                .number(number)
                .floor(floor)
                .status(status)
                .roomType(roomType)
                .activationStatus(ActivationStatus.ACTIVE)
                .build());
    }
}
