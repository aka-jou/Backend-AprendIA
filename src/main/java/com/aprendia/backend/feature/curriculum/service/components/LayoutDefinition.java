package com.aprendia.backend.feature.curriculum.service.components;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static com.aprendia.backend.feature.curriculum.service.components.CatalogModel.bad;

/**
 * Definición de un layout por componentes tal como llega en POST/PUT /layouts y POST /layouts/{id}/versions.
 *
 * El cliente puede enviarla de dos formas equivalentes:
 * - En el nivel superior del cuerpo: mecanica, catalogVersionMin y componentes.
 * - Dentro de atributos (forma que usa el editor web): atributos.mecanica, atributos.catalogVersionMin,
 *   atributos.componentes y atributos.version.
 *
 * Si llega de ambas formas, los valores deben coincidir. atributos.version es informativo: la versión del
 * layout la asigna el servidor (1 al crear, siguiente con POST /layouts/{id}/versions) y se devuelve en la
 * respuesta. Los errores de una definición enviada en atributos se reportan con el prefijo "atributos.".
 */
public record LayoutDefinition(String mechanic, Integer catalogVersionMin, List<Map<String, Object>> components,
                               String errorPrefix) {

    /** Claves de atributos que pertenecen a la definición; no se guardan en layouts.attributes. */
    public static final Set<String> ATTRIBUTE_KEYS = Set.of("version", "catalogVersionMin", "mecanica", "componentes");

    private static final String ATTRIBUTES_PREFIX = "atributos.";

    public static LayoutDefinition resolve(String mecanica, Integer catalogVersionMin,
                                           List<Map<String, Object>> componentes, Map<String, Object> atributos) {
        String topMechanic = blankToNull(mecanica);
        boolean hasTop = topMechanic != null || catalogVersionMin != null || componentes != null;
        Map<String, Object> attributes = atributos == null ? Map.of() : atributos;
        boolean hasAttributes = attributes.get("mecanica") != null || attributes.get("catalogVersionMin") != null
                || attributes.get("componentes") != null;

        if (!hasAttributes) {
            return new LayoutDefinition(topMechanic, catalogVersionMin, componentes, "");
        }

        String attrMechanic = readMechanic(attributes.get("mecanica"));
        Integer attrCatalogVersion = attributes.get("catalogVersionMin") == null ? null
                : CatalogModel.requireInt(attributes.get("catalogVersionMin"), ATTRIBUTES_PREFIX + "catalogVersionMin", 1);
        List<Map<String, Object>> attrComponents = readComponents(attributes.get("componentes"));
        if (attributes.get("version") != null) {
            CatalogModel.requireInt(attributes.get("version"), ATTRIBUTES_PREFIX + "version", 1);
        }

        if (hasTop && (!Objects.equals(topMechanic, attrMechanic)
                || !Objects.equals(catalogVersionMin, attrCatalogVersion)
                || !Objects.equals(componentes, attrComponents))) {
            throw bad("La definición del layout llegó en el nivel superior (mecanica, catalogVersionMin, componentes) y en "
                    + "atributos con valores distintos. Envíela en un solo lugar.");
        }
        return new LayoutDefinition(attrMechanic, attrCatalogVersion, attrComponents, ATTRIBUTES_PREFIX);
    }

    public boolean isComponentBased() {
        return mechanic != null;
    }

    /** atributos sin las claves de la definición, para guardar solo la configuración propia del layout. */
    public static Map<String, Object> withoutDefinition(Map<String, Object> atributos) {
        Map<String, Object> result = new LinkedHashMap<>(atributos == null ? Map.of() : atributos);
        ATTRIBUTE_KEYS.forEach(result::remove);
        return result;
    }

    private static String readMechanic(Object raw) {
        if (raw == null) {
            return null;
        }
        if (!(raw instanceof String text) || !CatalogModel.IDENTIFIER.matcher(text.trim()).matches()) {
            throw bad(ATTRIBUTES_PREFIX + "mecanica solo admite minúsculas, dígitos y guion bajo, ej. seleccion.");
        }
        return text.trim();
    }

    private static List<Map<String, Object>> readComponents(Object raw) {
        if (raw == null) {
            return null;
        }
        if (!(raw instanceof List<?> list)) {
            throw bad(ATTRIBUTES_PREFIX + "componentes debe ser una lista de objetos {id, tipo, rol, campo, estilo}.");
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            result.add(CatalogModel.requireObject(list.get(i), ATTRIBUTES_PREFIX + "componentes[" + i + "]"));
        }
        return result;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
