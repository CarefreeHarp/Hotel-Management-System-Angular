package com.example.demo.entities.enums;

/**
 * Ornamento de la papelería del hotel. El nombre de archivo es el mismo en la web
 * (public/images/ornaments/*.svg) y en los PDF (resources/pdf/ornaments/*.png).
 */
public enum DecorationMotif {
    BIRTHDAY("birthday"),
    HALLOWEEN("halloween"),
    CHRISTMAS("christmas"),
    NEW_YEAR("new-year");

    private final String fileName;

    DecorationMotif(String fileName) {
        this.fileName = fileName;
    }

    public String fileName() {
        return fileName;
    }
}
