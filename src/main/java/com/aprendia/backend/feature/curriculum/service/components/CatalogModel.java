package com.aprendia.backend.feature.curriculum.service.components;

import com.aprendia.backend.exception.BadRequestException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Catálogo de componentes que genera la app móvil (contrato, sección 5.1): mecánicas con sus roles y
 * piezas con los estilos por nombre que la app sabe dibujar.
 *
 * <pre>
 * { "catalogVersion": 1,
 *   "mecanicas":   [ { "id": "seleccion", "roles": { "respuesta": { "min": 1, "max": 1, "tipos": ["opcion"] } } } ],
 *   "componentes": [ { "tipo": "opcion", "estilo": { "ancho": ["1/2", "1/1"] } } ] }
 * </pre>
 *
 * {@link #parse} valida la estructura y {@link #checkExtends} aplica la regla de versiones del contrato:
 * una versión nueva puede agregar mecánicas, roles opcionales, piezas, tipos por rol y valores de
 * estilo, pero no quitar ni cambiar el significado de lo ya publicado.
 *
 * Clase sin dependencias de Spring: los errores se lanzan como {@link BadRequestException} con la
 * ruta del campo (p. ej. "mecanicas[0].roles.respuesta.max").
 */
public record CatalogModel(int version, Map<String, Mechanic> mechanics, Map<String, ComponentType> components) {

    /** Identificadores de mecánica, rol y pieza: minúsculas, dígitos y guion bajo (seleccion, respuesta, opcion). */
    static final Pattern IDENTIFIER = Pattern.compile("^[a-z][a-z0-9_]{0,49}$");
    /** Nombres de propiedad de estilo (tamano, ancho, proporcion). */
    static final Pattern STYLE_KEY = Pattern.compile("^[a-zA-Z][a-zA-Z0-9_]{0,49}$");

    public record Mechanic(String id, Map<String, Role> roles) {
    }

    public record Role(int min, int max, List<String> types) {
    }

    public record ComponentType(String type, Map<String, List<String>> styles) {
    }

    // ------------------------------------------------------------------ lectura y validación

    public static CatalogModel parse(Map<String, Object> json) {
        if (json == null) {
            throw bad("El catálogo es obligatorio.");
        }
        int version = requireInt(json.get("catalogVersion"), "catalogVersion", 1);

        Map<String, ComponentType> components = new LinkedHashMap<>();
        List<Object> rawComponents = requireNonEmptyList(json.get("componentes"), "componentes");
        for (int i = 0; i < rawComponents.size(); i++) {
            String path = "componentes[" + i + "]";
            Map<String, Object> item = requireObject(rawComponents.get(i), path);
            String type = requireIdentifier(item.get("tipo"), path + ".tipo");
            if (components.containsKey(type)) {
                throw bad(path + ".tipo: la pieza '" + type + "' está repetida.");
            }
            components.put(type, new ComponentType(type, parseStyles(item.get("estilo"), path + ".estilo")));
        }

        Map<String, Mechanic> mechanics = new LinkedHashMap<>();
        List<Object> rawMechanics = requireNonEmptyList(json.get("mecanicas"), "mecanicas");
        for (int i = 0; i < rawMechanics.size(); i++) {
            String path = "mecanicas[" + i + "]";
            Map<String, Object> item = requireObject(rawMechanics.get(i), path);
            String id = requireIdentifier(item.get("id"), path + ".id");
            if (mechanics.containsKey(id)) {
                throw bad(path + ".id: la mecánica '" + id + "' está repetida.");
            }
            Map<String, Object> rawRoles = requireObject(item.get("roles"), path + ".roles");
            if (rawRoles.isEmpty()) {
                throw bad(path + ".roles debe definir al menos un rol.");
            }
            Map<String, Role> roles = new LinkedHashMap<>();
            for (Map.Entry<String, Object> entry : rawRoles.entrySet()) {
                String rolePath = path + ".roles." + entry.getKey();
                if (!IDENTIFIER.matcher(entry.getKey()).matches()) {
                    throw bad(rolePath + ": el nombre del rol solo admite minúsculas, dígitos y guion bajo.");
                }
                roles.put(entry.getKey(), parseRole(entry.getValue(), rolePath, components.keySet()));
            }
            mechanics.put(id, new Mechanic(id, Collections.unmodifiableMap(roles)));
        }
        return new CatalogModel(version, Collections.unmodifiableMap(mechanics), Collections.unmodifiableMap(components));
    }

    private static Role parseRole(Object raw, String path, Set<String> knownTypes) {
        Map<String, Object> role = requireObject(raw, path);
        int min = requireInt(role.get("min"), path + ".min", 0);
        int max = requireInt(role.get("max"), path + ".max", 1);
        if (max < min) {
            throw bad(path + ".max (" + max + ") no puede ser menor que min (" + min + ").");
        }
        List<String> types = requireStringList(role.get("tipos"), path + ".tipos");
        for (String type : types) {
            if (!knownTypes.contains(type)) {
                throw bad(path + ".tipos: la pieza '" + type + "' no está definida en componentes.");
            }
        }
        return new Role(min, max, types);
    }

    private static Map<String, List<String>> parseStyles(Object raw, String path) {
        if (raw == null) {
            return Map.of();
        }
        Map<String, Object> styles = requireObject(raw, path);
        Map<String, List<String>> result = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : styles.entrySet()) {
            String stylePath = path + "." + entry.getKey();
            if (!STYLE_KEY.matcher(entry.getKey()).matches()) {
                throw bad(stylePath + ": nombre de estilo no válido.");
            }
            result.put(entry.getKey(), requireStringList(entry.getValue(), stylePath));
        }
        return Collections.unmodifiableMap(result);
    }

    // ------------------------------------------------------------------ vista para el editor web

    /**
     * El catálogo en la forma de GET /layout-catalog, armado desde el modelo validado (no desde el JSON
     * guardado) para que la respuesta tenga siempre las mismas claves y en el mismo orden:
     * {catalogVersion, mecanicas: [{id, roles: {rol: {min, max, tipos}}}], componentes: [{tipo, estilo}]}.
     */
    public Map<String, Object> toView() {
        List<Map<String, Object>> mechanicList = new ArrayList<>();
        for (Mechanic mechanic : mechanics.values()) {
            Map<String, Object> roles = new LinkedHashMap<>();
            for (Map.Entry<String, Role> entry : mechanic.roles().entrySet()) {
                Role role = entry.getValue();
                Map<String, Object> roleView = new LinkedHashMap<>();
                roleView.put("min", role.min());
                roleView.put("max", role.max());
                roleView.put("tipos", role.types());
                roles.put(entry.getKey(), roleView);
            }
            Map<String, Object> mechanicView = new LinkedHashMap<>();
            mechanicView.put("id", mechanic.id());
            mechanicView.put("roles", roles);
            mechanicList.add(mechanicView);
        }
        List<Map<String, Object>> componentList = new ArrayList<>();
        for (ComponentType component : components.values()) {
            Map<String, Object> componentView = new LinkedHashMap<>();
            componentView.put("tipo", component.type());
            componentView.put("estilo", new LinkedHashMap<>(component.styles()));
            componentList.add(componentView);
        }
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("catalogVersion", version);
        view.put("mecanicas", mechanicList);
        view.put("componentes", componentList);
        return view;
    }

    // ------------------------------------------------------------------ regla de versiones

    /**
     * Esta versión debe conservar todo lo publicado en {@code previous}: mismas mecánicas, mismos roles
     * con el mismo min y max, los mismos tipos por rol, las mismas piezas y los mismos valores de estilo.
     * Puede agregar; un rol nuevo en una mecánica existente debe ser opcional (min 0), porque los layouts
     * ya publicados no lo tienen.
     */
    public void checkExtends(CatalogModel previous) {
        if (version <= previous.version()) {
            throw new IllegalStateException("La versión nueva debe ser mayor que la anterior.");
        }
        String suffix = " (respecto de la versión " + previous.version() + ")";
        for (Mechanic oldMechanic : previous.mechanics().values()) {
            Mechanic mechanic = mechanics.get(oldMechanic.id());
            if (mechanic == null) {
                throw bad("mecanicas: falta la mecánica '" + oldMechanic.id() + "'. Una mecánica publicada no se puede quitar" + suffix + ".");
            }
            for (Map.Entry<String, Role> entry : oldMechanic.roles().entrySet()) {
                Role role = mechanic.roles().get(entry.getKey());
                String rolePath = "mecanicas[" + oldMechanic.id() + "].roles." + entry.getKey();
                if (role == null) {
                    throw bad(rolePath + ": el rol se quitó. Un rol publicado no se puede quitar" + suffix + ".");
                }
                Role oldRole = entry.getValue();
                if (role.min() != oldRole.min() || role.max() != oldRole.max()) {
                    throw bad(rolePath + ": min y max no pueden cambiar (antes " + oldRole.min() + "-" + oldRole.max()
                            + ", ahora " + role.min() + "-" + role.max() + ")" + suffix + ".");
                }
                for (String type : oldRole.types()) {
                    if (!role.types().contains(type)) {
                        throw bad(rolePath + ".tipos: falta la pieza '" + type + "'" + suffix + ".");
                    }
                }
            }
            for (Map.Entry<String, Role> entry : mechanic.roles().entrySet()) {
                if (!oldMechanic.roles().containsKey(entry.getKey()) && entry.getValue().min() > 0) {
                    throw bad("mecanicas[" + mechanic.id() + "].roles." + entry.getKey()
                            + ": un rol nuevo en una mecánica publicada debe tener min 0; los layouts existentes no lo incluyen.");
                }
            }
        }
        for (ComponentType oldComponent : previous.components().values()) {
            ComponentType component = components.get(oldComponent.type());
            if (component == null) {
                throw bad("componentes: falta la pieza '" + oldComponent.type() + "'. Una pieza publicada no se puede quitar" + suffix + ".");
            }
            for (Map.Entry<String, List<String>> entry : oldComponent.styles().entrySet()) {
                List<String> values = component.styles().get(entry.getKey());
                String stylePath = "componentes[" + oldComponent.type() + "].estilo." + entry.getKey();
                if (values == null) {
                    throw bad(stylePath + ": el estilo se quitó" + suffix + ".");
                }
                for (String value : entry.getValue()) {
                    if (!values.contains(value)) {
                        throw bad(stylePath + ": falta el valor '" + value + "'" + suffix + ".");
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ utilidades de lectura de JSON

    static BadRequestException bad(String message) {
        return new BadRequestException(message);
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> requireObject(Object value, String path) {
        if (!(value instanceof Map<?, ?> map)) {
            throw bad(path + " debe ser un objeto JSON.");
        }
        return (Map<String, Object>) map;
    }

    @SuppressWarnings("unchecked")
    static List<Object> requireNonEmptyList(Object value, String path) {
        if (!(value instanceof List<?> list) || list.isEmpty()) {
            throw bad(path + " debe ser una lista con al menos un elemento.");
        }
        return (List<Object>) list;
    }

    static List<String> requireStringList(Object value, String path) {
        List<Object> raw = requireNonEmptyList(value, path);
        Set<String> result = new LinkedHashSet<>();
        for (int i = 0; i < raw.size(); i++) {
            if (!(raw.get(i) instanceof String text) || text.isBlank()) {
                throw bad(path + "[" + i + "] debe ser un texto no vacío.");
            }
            if (!result.add(text.trim())) {
                throw bad(path + "[" + i + "]: el valor '" + text.trim() + "' está repetido.");
            }
        }
        return List.copyOf(new ArrayList<>(result));
    }

    static String requireIdentifier(Object value, String path) {
        if (!(value instanceof String text) || !IDENTIFIER.matcher(text).matches()) {
            throw bad(path + " es obligatorio y solo admite minúsculas, dígitos y guion bajo (máx. 50, inicia con letra).");
        }
        return text;
    }

    static int requireInt(Object value, String path, int minimum) {
        long number;
        if (value instanceof Integer || value instanceof Long || value instanceof Short) {
            number = ((Number) value).longValue();
        } else if (value instanceof Number decimal && decimal.doubleValue() == Math.rint(decimal.doubleValue())) {
            number = (long) decimal.doubleValue();
        } else {
            throw bad(path + " es obligatorio y debe ser un número entero.");
        }
        if (number < minimum || number > Integer.MAX_VALUE) {
            throw bad(path + " debe ser un entero mayor o igual a " + minimum + ".");
        }
        return (int) number;
    }
}
