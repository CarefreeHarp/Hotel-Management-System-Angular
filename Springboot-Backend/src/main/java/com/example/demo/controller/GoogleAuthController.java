package com.example.demo.controller;

import com.example.demo.dto.response.LoginResponseDTO;
import com.example.demo.service.GoogleAuthService;
import com.example.demo.service.GoogleTokenVerifier;
import com.example.demo.dto.request.GoogleLoginRequestDTO;
import com.example.demo.dto.request.GoogleProfileRequestDTO;
import com.example.demo.dto.response.GoogleProfileDTO;
import com.example.demo.dto.response.GoogleConfigDTO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Expone la configuración, la identificación y el acceso de clientes mediante Google. */
@RestController
@RequestMapping("/auth/google")
public class GoogleAuthController {
    private final GoogleAuthService auth;
    private final GoogleTokenVerifier verifier;

    public GoogleAuthController(GoogleAuthService auth, GoogleTokenVerifier verifier) {
        this.auth = auth;
        this.verifier = verifier;
    }

    // Entrega el identificador público usado para dibujar el botón oficial de Google.
    @GetMapping("/config")
    public GoogleConfigDTO config() {
        return new GoogleConfigDTO(verifier.clientId());
    }

    // La credencial de Google viaja en el cuerpo. La respuesta contiene el JWT propio después de verificarla.
    @PostMapping
    public LoginResponseDTO login(@RequestBody GoogleLoginRequestDTO request) {
        return auth.login(request);
    }

    // Devuelve nombre, apellido y correo verificados para completar un registro nuevo.
    @PostMapping("/profile")
    public GoogleProfileDTO profile(@RequestBody GoogleProfileRequestDTO request) {
        return auth.profile(request);
    }
}
