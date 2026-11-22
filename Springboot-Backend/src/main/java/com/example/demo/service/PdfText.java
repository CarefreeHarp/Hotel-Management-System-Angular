package com.example.demo.service;

import java.text.Bidi;
import java.text.BreakIterator;
import java.util.Locale;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.Map;
import org.springframework.web.util.HtmlUtils;

/** Prepara texto aislado para el motor PDF, que no realiza presentación bidireccional. */
final class PdfText {
    private static final Map<Integer, int[]> ARABIC_FORMS = arabicForms();

    private PdfText() { }

    static String escape(Object value) {
        String text = value == null ? "" : value.toString();
        if (text.codePoints().anyMatch(PdfText::isRightToLeft)) {
            text = reorder(shapeArabic(text));
        }
        return HtmlUtils.htmlEscape(text, "UTF-8");
    }

    // Unicode define las formas de presentación. NFKC permite vincularlas con la letra base.
    private static Map<Integer, int[]> arabicForms() {
        Map<Integer, int[]> forms = new HashMap<>();
        for (int character = 0xFB50; character <= 0xFEFF; character++) {
            String name = Character.getName(character);
            if (name == null) continue;
            int position = name.endsWith("ISOLATED FORM") ? 0 : name.endsWith("FINAL FORM") ? 1
                : name.endsWith("INITIAL FORM") ? 2 : name.endsWith("MEDIAL FORM") ? 3 : -1;
            if (position < 0) continue;
            String base = Normalizer.normalize(new String(Character.toChars(character)), Normalizer.Form.NFKC);
            if (base.codePointCount(0, base.length()) != 1) continue;
            forms.computeIfAbsent(base.codePointAt(0), ignored -> new int[4])[position] = character;
        }
        return forms;
    }

    private static String shapeArabic(String text) {
        int[] characters = text.codePoints().toArray();
        StringBuilder shaped = new StringBuilder();
        for (int index = 0; index < characters.length; index++) {
            int[] current = ARABIC_FORMS.get(characters[index]);
            if (current == null) {
                shaped.appendCodePoint(characters[index]);
                continue;
            }
            int previousIndex = neighbor(characters, index, -1);
            int nextIndex = neighbor(characters, index, 1);
            int[] previous = previousIndex < 0 ? null : ARABIC_FORMS.get(characters[previousIndex]);
            int[] next = nextIndex < 0 ? null : ARABIC_FORMS.get(characters[nextIndex]);
            boolean joinsPrevious = previous != null && previous[2] != 0 && current[1] != 0;
            boolean joinsNext = next != null && current[2] != 0 && next[1] != 0;
            int form = joinsPrevious && joinsNext ? 3 : joinsPrevious ? 1 : joinsNext ? 2 : 0;
            shaped.appendCodePoint(current[form] == 0 ? characters[index] : current[form]);
        }
        return shaped.toString();
    }

    private static int neighbor(int[] characters, int index, int step) {
        int position = index + step;
        while (position >= 0 && position < characters.length && Character.getType(characters[position]) == Character.NON_SPACING_MARK) {
            position += step;
        }
        return position >= 0 && position < characters.length ? position : -1;
    }

    // Bidi divide el texto en tramos direccionales. Los tramos RTL se invierten sin alterar los números.
    private static String reorder(String text) {
        Bidi bidi = new Bidi(text, Bidi.DIRECTION_DEFAULT_RIGHT_TO_LEFT);
        int count = bidi.getRunCount();
        byte[] levels = new byte[count];
        Integer[] order = new Integer[count];
        for (int index = 0; index < count; index++) {
            levels[index] = (byte) bidi.getRunLevel(index);
            order[index] = index;
        }
        Bidi.reorderVisually(levels, 0, order, 0, count);
        StringBuilder result = new StringBuilder();
        for (int index : order) {
            String run = text.substring(bidi.getRunStart(index), bidi.getRunLimit(index));
            result.append((bidi.getRunLevel(index) & 1) == 0 ? run : reverseCharacters(run));
        }
        return result.toString();
    }

    // Conserva las marcas combinantes junto a su letra al invertir el orden visual.
    private static String reverseCharacters(String text) {
        BreakIterator boundaries = BreakIterator.getCharacterInstance(Locale.ROOT);
        boundaries.setText(text);
        StringBuilder result = new StringBuilder();
        int end = boundaries.last();
        for (int start = boundaries.previous(); start != BreakIterator.DONE; start = boundaries.previous()) {
            result.append(text, start, end);
            end = start;
        }
        return result.toString();
    }

    private static boolean isRightToLeft(int character) {
        byte direction = Character.getDirectionality(character);
        return direction == Character.DIRECTIONALITY_RIGHT_TO_LEFT
            || direction == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC;
    }
}
