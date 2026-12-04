package com.aprendia.backend.feature.curriculum.service.components;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static com.aprendia.backend.feature.curriculum.service.components.CatalogModel.bad;

/**
 * Valida el contenido de un ejercicio (instrucción y config/contexto) contra los componentes de su
 * layout (contrato, secciones 5.3 y 6). Cada componente lee el valor indicado en "campo":
 *
 * - texto:  texto no vacío.
 * - imagen: URL HTTPS de un host permitido y su descripción para lector de pantalla, que va en el campo
 *           hermano terminado en "Alt" (contexto.mainImageUrl -> contexto.mainImageAlt).
 * - opcion: lista de opciones con "text" no vacío. En la mecánica "seleccion": al menos dos opciones,
 *           "isCorrect" (true/false) en cada una y exactamente una correcta.
 * - otra pieza del catálogo sin regla propia: el campo debe venir.
 *
 * En la API el contexto del ejercicio se llama "config" y la instrucción "instruction"; los mensajes
 * usan esos nombres para que el frontend ubique el campo.
 */
public final class ComponentContentRules {

    public static final String MECHANIC_SELECCION = "seleccion";
    public static final String TYPE_TEXT = "texto";
    public static final String TYPE_IMAGE = "imagen";
    public static final String TYPE_OPTION = "opcion";

    private ComponentContentRules() {
    }

    /**
     * @param instructionPath nombre del campo de instrucción en los mensajes (ej. "exercises[0].instruction")
     * @param configPath      nombre del contexto en los mensajes (ej. "exercises[0].config")
     * @param allowedHosts    hosts permitidos para imágenes ("images.it2id.cc", "*.it2id.cc"); vacío = cualquier host HTTPS
     */
    public static void validate(String mechanic, List<Map<String, Object>> components, String instruction,
                                Map<String, Object> config, String instructionPath, String configPath,
                                Set<String> allowedHosts) {
        for (Map<String, Object> component : components) {
            String type = String.valueOf(component.get("tipo"));
            String field = String.valueOf(component.get("campo"));
            String path = displayPath(field, instructionPath, configPath);
            Object value = resolve(field, instruction, config);

            switch (type) {
                case TYPE_TEXT -> requireText(value, path);
                case TYPE_IMAGE -> {
                    requireImageUrl(value, path, allowedHosts);
                    String altField = altField(field);
                    requireText(resolve(altField, instruction, config), displayPath(altField, instructionPath, configPath),
                            " Describe la imagen para el lector de pantalla, sin revelar la respuesta.");
                }
                case TYPE_OPTION -> validateOptions(mechanic, value, path);
                default -> {
                    if (value == null) {
                        throw bad(path + " es obligatorio: lo usa el componente '" + component.get("id") + "' del layout.");
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ piezas

    private static void validateOptions(String mechanic, Object value, String path) {
        if (!(value instanceof List<?> options) || options.isEmpty()) {
            throw bad(path + " debe ser una lista de opciones.");
        }
        boolean seleccion = MECHANIC_SELECCION.equals(mechanic);
        if (seleccion && options.size() < 2) {
            throw bad(path + " debe tener al menos dos opciones.");
        }
        Set<String> ids = new HashSet<>();
        int correct = 0;
        for (int i = 0; i < options.size(); i++) {
            String optionPath = path + "[" + i + "]";
            if (!(options.get(i) instanceof Map<?, ?> option)) {
                throw bad(optionPath + " debe ser un objeto con \"text\".");
            }
            requireText(option.get("text"), optionPath + ".text");
            Object id = option.get("id");
            if (id != null && (!(id instanceof String text) || text.isBlank() || !ids.add(text.trim()))) {
                throw bad(optionPath + ".id debe ser un texto no vacío y no repetirse.");
            }
            if (seleccion) {
                if (!(option.get("isCorrect") instanceof Boolean isCorrect)) {
                    throw bad(optionPath + ".isCorrect es obligatorio (true o false).");
                }
                if (isCorrect) {
                    correct++;
                }
            }
        }
        if (seleccion && correct != 1) {
            throw bad(path + " debe tener exactamente una opción con isCorrect: true (hay " + correct + ").");
        }
    }

    private static void requireImageUrl(Object value, String path, Set<String> allowedHosts) {
        if (!(value instanceof String text) || text.isBlank()) {
            throw bad(path + " es obligatorio (URL HTTPS de la imagen).");
        }
        URI uri;
        try {
            uri = new URI(text.trim());
        } catch (URISyntaxException e) {
            throw bad(path + " no es una URL válida.");
        }
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) {
            throw bad(path + " debe ser una URL HTTPS.");
        }
        if (!isAllowedHost(uri.getHost(), allowedHosts)) {
            throw bad(path + ": el host '" + uri.getHost() + "' no está permitido. Hosts permitidos: "
                    + String.join(", ", allowedHosts) + ".");
        }
    }

    /** "images.it2id.cc" coincide exacto; "*.it2id.cc" acepta cualquier subdominio de it2id.cc. */
    static boolean isAllowedHost(String host, Set<String> allowedHosts) {
        if (allowedHosts == null || allowedHosts.isEmpty()) {
            return true;
        }
        String normalized = host.toLowerCase(Locale.ROOT);
        for (String allowed : allowedHosts) {
            String rule = allowed.trim().toLowerCase(Locale.ROOT);
            if (rule.startsWith("*.")) {
                if (normalized.endsWith(rule.substring(1))) {
                    return true;
                }
            } else if (normalized.equals(rule)) {
                return true;
            }
        }
        return false;
    }

    private static void requireText(Object value, String path) {
        requireText(value, path, "");
    }

    private static void requireText(Object value, String path, String hint) {
        if (!(value instanceof String text) || text.isBlank()) {
            throw bad(path + " es obligatorio y debe ser un texto no vacío." + hint);
        }
    }

    // ------------------------------------------------------------------ rutas de campo

    /** contexto.mainImageUrl -> contexto.mainImageAlt ; contexto.foto -> contexto.fotoAlt */
    static String altField(String field) {
        return field.endsWith("Url") ? field.substring(0, field.length() - 3) + "Alt" : field + "Alt";
    }

    static Object resolve(String field, String instruction, Map<String, Object> config) {
        if ("instruccion".equals(field)) {
            return instruction;
        }
        String[] parts = field.split("\\.");
        Object current = config;
        for (int i = 1; i < parts.length; i++) {
            if (!(current instanceof Map<?, ?> map)) {
                return null;
            }
            current = map.get(parts[i]);
        }
        return current;
    }

    static String displayPath(String field, String instructionPath, String configPath) {
        if ("instruccion".equals(field)) {
            return instructionPath;
        }
        return configPath + field.substring("contexto".length());
    }
}
