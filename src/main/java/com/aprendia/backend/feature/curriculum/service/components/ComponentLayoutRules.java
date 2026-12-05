package com.aprendia.backend.feature.curriculum.service.components;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import static com.aprendia.backend.feature.curriculum.service.components.CatalogModel.bad;
import static com.aprendia.backend.feature.curriculum.service.components.CatalogModel.requireObject;

/**
 * Valida la definición de un layout por componentes contra un catálogo (contrato, secciones 5.2 y 6).
 *
 * Cada componente es {"id", "tipo", "rol", "campo", "estilo"}:
 * - tipo: pieza definida en el catálogo; rol: rol de la mecánica que admite esa pieza.
 * - campo: de dónde sale el dato del ejercicio: "instruccion" o "contexto.&lt;ruta&gt;".
 * - estilo: solo propiedades y valores con nombre definidos para la pieza (sin píxeles ni colores).
 * - La posición en pantalla la define el orden de la lista: no se aceptan order, row, col ni otros campos.
 * - La cantidad de componentes por rol respeta min y max de la mecánica (layouts sin piezas obligatorias
 *   se rechazan).
 *
 * Devuelve la lista normalizada (claves en orden fijo, estilo siempre presente) para guardarla tal cual.
 */
public final class ComponentLayoutRules {

    static final Set<String> COMPONENT_KEYS = Set.of("id", "tipo", "rol", "campo", "estilo");
    /** "instruccion" o "contexto.mainImageUrl", "contexto.options", "contexto.pregunta.texto"... */
    static final Pattern FIELD = Pattern.compile("^(instruccion|contexto(\\.[A-Za-z][A-Za-z0-9_]{0,49}){1,5})$");

    private ComponentLayoutRules() {
    }

    public static List<Map<String, Object>> validate(CatalogModel catalog, String mechanicId,
                                                     List<Map<String, Object>> components) {
        return validate(catalog, mechanicId, components, "");
    }

    /**
     * @param prefix antepuesto a la ruta de cada error ("atributos." cuando la definición llegó dentro de
     *               atributos), para que el mensaje señale el campo tal como lo envió el cliente.
     */
    public static List<Map<String, Object>> validate(CatalogModel catalog, String mechanicId,
                                                     List<Map<String, Object>> components, String prefix) {
        CatalogModel.Mechanic mechanic = catalog.mechanics().get(mechanicId);
        if (mechanic == null) {
            throw bad(prefix + "mecanica: '" + mechanicId + "' no existe en el catálogo versión " + catalog.version()
                    + ". Disponibles: " + String.join(", ", catalog.mechanics().keySet()) + ".");
        }
        if (components == null || components.isEmpty()) {
            throw bad(prefix + "componentes es obligatorio en un layout por componentes y debe tener al menos un elemento.");
        }

        Set<String> ids = new HashSet<>();
        Map<String, Integer> perRole = new HashMap<>();
        List<Map<String, Object>> normalized = new ArrayList<>();
        for (int i = 0; i < components.size(); i++) {
            String path = prefix + "componentes[" + i + "]";
            Map<String, Object> component = requireObject(components.get(i), path);
            for (String key : component.keySet()) {
                if (!COMPONENT_KEYS.contains(key)) {
                    throw bad(path + "." + key + " no está permitido. Un componente solo admite id, tipo, rol, campo y estilo;"
                            + " la posición la define el orden de la lista y los colores los pone la app.");
                }
            }

            String id = CatalogModel.requireIdentifier(component.get("id"), path + ".id");
            if (!ids.add(id)) {
                throw bad(path + ".id: '" + id + "' está repetido en el layout.");
            }

            String type = CatalogModel.requireIdentifier(component.get("tipo"), path + ".tipo");
            CatalogModel.ComponentType componentType = catalog.components().get(type);
            if (componentType == null) {
                throw bad(path + ".tipo: la pieza '" + type + "' no existe en el catálogo versión " + catalog.version()
                        + ". Disponibles: " + String.join(", ", catalog.components().keySet()) + ".");
            }

            String roleName = CatalogModel.requireIdentifier(component.get("rol"), path + ".rol");
            CatalogModel.Role role = mechanic.roles().get(roleName);
            if (role == null) {
                throw bad(path + ".rol: la mecánica '" + mechanicId + "' no tiene el rol '" + roleName
                        + "'. Roles: " + String.join(", ", mechanic.roles().keySet()) + ".");
            }
            if (!role.types().contains(type)) {
                throw bad(path + ": el rol '" + roleName + "' de '" + mechanicId + "' no admite la pieza '" + type
                        + "'. Admite: " + String.join(", ", role.types()) + ".");
            }
            perRole.merge(roleName, 1, Integer::sum);

            if (!(component.get("campo") instanceof String field) || !FIELD.matcher(field).matches()) {
                throw bad(path + ".campo es obligatorio: \"instruccion\" o \"contexto.<campo>\" (ej. contexto.mainImageUrl).");
            }

            Map<String, Object> style = validateStyle(component.get("estilo"), componentType, path + ".estilo");

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", id);
            item.put("tipo", type);
            item.put("rol", roleName);
            item.put("campo", field);
            item.put("estilo", style);
            normalized.add(item);
        }

        for (Map.Entry<String, CatalogModel.Role> entry : mechanic.roles().entrySet()) {
            int count = perRole.getOrDefault(entry.getKey(), 0);
            CatalogModel.Role role = entry.getValue();
            if (count < role.min()) {
                throw bad(prefix + "componentes: falta la pieza obligatoria con rol '" + entry.getKey() + "' ("
                        + String.join(" o ", role.types()) + "). La mecánica '" + mechanicId + "' requiere "
                        + range(role) + " con ese rol (hay " + count + ").");
            }
            if (count > role.max()) {
                throw bad(prefix + "componentes: sobran piezas con rol '" + entry.getKey() + "'. La mecánica '"
                        + mechanicId + "' admite " + range(role) + " con ese rol (hay " + count + ").");
            }
        }
        return normalized;
    }

    private static Map<String, Object> validateStyle(Object raw, CatalogModel.ComponentType type, String path) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (raw == null) {
            return result;
        }
        Map<String, Object> style = requireObject(raw, path);
        for (Map.Entry<String, Object> entry : style.entrySet()) {
            List<String> allowed = type.styles().get(entry.getKey());
            if (allowed == null) {
                String available = type.styles().isEmpty() ? "ninguno" : String.join(", ", type.styles().keySet());
                throw bad(path + "." + entry.getKey() + ": la pieza '" + type.type() + "' no tiene ese estilo. Estilos: "
                        + available + ".");
            }
            if (!(entry.getValue() instanceof String value) || !allowed.contains(value)) {
                throw bad(path + "." + entry.getKey() + " debe ser uno de: " + String.join(", ", allowed) + ".");
            }
            result.put(entry.getKey(), value);
        }
        return result;
    }

    private static String range(CatalogModel.Role role) {
        if (role.min() == role.max()) {
            return role.min() == 1 ? "exactamente 1 componente" : "exactamente " + role.min() + " componentes";
        }
        return "entre " + role.min() + " y " + role.max() + " componentes";
    }
}
