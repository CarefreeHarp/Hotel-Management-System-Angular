package com.example.demo.controller;

import com.example.demo.dto.TimeState;
import com.example.demo.service.interfaces.AdministratorService;
import com.example.demo.service.TimeService;
import java.time.LocalDateTime;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/time")
@CrossOrigin("http://localhost:4200")
public class TimeController {
    private final TimeService time;
    private final AdministratorService administrators;

    public TimeController(TimeService time, AdministratorService administrators) {
        this.time = time;
        this.administrators = administrators;
    }

    @GetMapping
    public TimeState readTime() {
        return time.state();
    }

    /** La identidad sigue viniendo de la URL. Se comprueba el administrador, sin introducir sesión ni guards. */
    @PostMapping("/advance")
    public TimeState advanceTime(@RequestParam Integer adminId, @RequestBody AdvanceTime request) {
        administrators.findById(adminId);
        return time.advanceTo(request.destination());
    }

    public record AdvanceTime(LocalDateTime destination) { }
}
