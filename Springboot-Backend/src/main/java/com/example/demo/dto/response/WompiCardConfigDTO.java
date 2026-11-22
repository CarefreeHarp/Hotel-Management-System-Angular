package com.example.demo.dto.response;

public record WompiCardConfigDTO(
    String publicKey,
    String apiUrl,
    String acceptanceToken,
    String termsUrl,
    String personalDataToken,
    String privacyUrl
) {}
