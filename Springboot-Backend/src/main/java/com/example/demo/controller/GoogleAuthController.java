package com.example.demo.controller;

import com.example.demo.dto.ClientDetailDTO;
import com.example.demo.service.GoogleAuthService;
import com.example.demo.service.GoogleTokenVerifier;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** Endpoints de Google separados del acceso tradicional para mantener sus contratos actuales. */
@RestController
@RequestMapping("/auth/google")
@CrossOrigin("http://localhost:4200")
public class GoogleAuthController {
    private final GoogleAuthService auth;
    private final GoogleTokenVerifier verifier;

    public GoogleAuthController(GoogleAuthService auth, GoogleTokenVerifier verifier) {
        this.auth = auth;
        this.verifier = verifier;
    }

    // Entrega el identificador público usado para dibujar el botón oficial de Google.
    @GetMapping("/config")
    public Map<String, String> config() {
        return Map.of("clientId", verifier.clientId());
    }

    // El token viaja en el cuerpo de un POST, nunca en la URL ni en los reportes de navegación.
    @PostMapping
    public ClientDetailDTO login(@RequestBody GoogleAuthService.Request request) {
        return auth.login(request);
    }

    // Devuelve nombre, apellido y correo verificados para completar un registro nuevo.
    @PostMapping("/profile")
    public GoogleAuthService.GoogleProfile profile(@RequestBody GoogleAuthService.Request request) {
        return auth.profile(request);
    }
}
