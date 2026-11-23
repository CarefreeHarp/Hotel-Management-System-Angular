package com.example.demo.controller;

import com.example.demo.dto.response.TimeStateDTO;
import com.example.demo.dto.request.AdvanceTimeRequestDTO;
import com.example.demo.service.DecorationCalendar;
import com.example.demo.service.interfaces.AdministratorService;
import com.example.demo.service.TimeService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/time")
public class TimeController {
    private final TimeService time;
    private final AdministratorService administrators;

    public TimeController(TimeService time, AdministratorService administrators) {
        this.time = time;
        this.administrators = administrators;
    }

    /**
     * Ruta pública que Angular ya consulta cada 500 ms. Lleva la festividad pública de la fecha
     * hotelera, así la portada anónima se actualiza al cambiar el día sin abrir otra ruta sin sesión.
     */
    @GetMapping
    public TimeStateDTO readTime() {
        return withHoliday(time.state());
    }

    /** La identidad sigue viniendo de la URL. Se comprueba el administrador, sin introducir sesión ni guards. */
    @PostMapping("/advance")
    public TimeStateDTO advanceTime(
        @RequestParam Integer adminId,
        @RequestBody AdvanceTimeRequestDTO request
    ) {
        administrators.findById(adminId);
        return withHoliday(time.advanceTo(request.destination()));
    }

    // Se usa la misma lectura del reloj para que la fecha y la festividad nunca difieran cerca de medianoche.
    private TimeStateDTO withHoliday(TimeStateDTO state) {
        return state.withHoliday(DecorationCalendar
            .holiday(state.currentDateTime().toLocalDate())
            .orElse(null));
    }
}
