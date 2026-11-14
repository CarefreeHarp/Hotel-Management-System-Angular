package com.example.demo.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Correo de la cuenta que solicita un enlace. */
public record EmailRequestDTO(@NotBlank
@Email
@Size(max = 100)
String email) { }
