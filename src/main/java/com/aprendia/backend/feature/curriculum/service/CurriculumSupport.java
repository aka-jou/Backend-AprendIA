package com.aprendia.backend.feature.curriculum.service;

import com.aprendia.backend.common.security.RoleNames;
import com.aprendia.backend.exception.BadRequestException;
import com.aprendia.backend.exception.ResourceNotFoundException;
import com.aprendia.backend.feature.curriculum.entities.Layout;
import com.aprendia.backend.feature.curriculum.entities.LearningResource;
import com.aprendia.backend.feature.curriculum.entities.Reactivo;
import com.aprendia.backend.feature.curriculum.entities.Topic;
import com.aprendia.backend.feature.curriculum.entities.Unit;
import com.aprendia.backend.feature.curriculum.entities.Workbook;
import com.aprendia.backend.feature.curriculum.repository.LearningResourceRepository;
import com.aprendia.backend.feature.curriculum.repository.ReactivoRepository;
import com.aprendia.backend.feature.curriculum.repository.TopicRepository;
import com.aprendia.backend.feature.curriculum.repository.UnitRepository;
import com.aprendia.backend.feature.curriculum.repository.WorkbookRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Reglas comunes del módulo curricular: quién gestiona contenido, qué registros son visibles y
 * cómo se resuelven las referencias.
 *
 * Visibilidad:
 * - Un registro con deleted_at no existe para la API (404).
 * - Quien no gestiona contenido (ni ADMINISTRADOR ni ASESOR_PEDAGOGICO) solo ve cuadernillos,
 *   unidades, temas y recursos con status = true y lo que cuelga de ellos; uno desactivado responde
 *   404 igual que uno inexistente. Los gestores los ven siempre por ID, y en los listados con
 *   incluirInactivos=true.
 * - Con los reactivos pasa lo mismo: sin permisos de gestión solo existen los de status = active.
 * - Reactivos de layouts por componentes: además deben poder mostrarse en la app que hace la petición
 *   (ver {@link #canDisplay}); si no, responden 404 igual que uno inexistente.
 */
@Component
public class CurriculumSupport {

    /** Encabezado con el que la app indica la versión de catálogo de componentes que sabe mostrar. */
    public static final String CATALOG_VERSION_HEADER = "X-Catalog-Version";

    /** Roles que pueden crear, editar y eliminar contenido curricular, y ver borradores. */
    public static final Set<String> MANAGER_AUTHORITIES = Set.of(RoleNames.ADMINISTRADOR, RoleNames.ASESOR_PEDAGOGICO);

    @Autowired
    private WorkbookRepository workbookRepository;

    @Autowired
    private UnitRepository unitRepository;

    @Autowired
    private TopicRepository topicRepository;

    @Autowired
    private LearningResourceRepository learningResourceRepository;

    @Autowired
    private ReactivoRepository reactivoRepository;

    public boolean canManage() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(MANAGER_AUTHORITIES::contains);
    }

    // ---------- Lecturas: registro de la ruta (path variable o query param) -> 404 ----------

    public Workbook findVisibleWorkbook(Long id) {
        Workbook workbook = workbookRepository.findActiveById(id)
                .orElseThrow(() -> workbookNotFound(id));
        if (!canManage() && !Boolean.TRUE.equals(workbook.getStatus())) {
            throw workbookNotFound(id);
        }
        return workbook;
    }

    public Unit findVisibleUnit(Long id) {
        Unit unit = unitRepository.findActiveById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Unidad no encontrada con ID: " + id));
        if (!canManage() && !isVisible(unit)) {
            throw new ResourceNotFoundException("Unidad no encontrada con ID: " + id);
        }
        return unit;
    }

    public Topic findVisibleTopic(Long id) {
        Topic topic = topicRepository.findActiveById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tema no encontrado con ID: " + id));
        if (!canManage() && !isVisible(topic)) {
            throw new ResourceNotFoundException("Tema no encontrado con ID: " + id);
        }
        return topic;
    }

    public LearningResource findVisibleResource(Long id) {
        LearningResource resource = learningResourceRepository.findActiveById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Recurso didáctico no encontrado con ID: " + id));
        if (!canManage() && !(Boolean.TRUE.equals(resource.getStatus()) && isVisible(resource.getTopic()))) {
            throw new ResourceNotFoundException("Recurso didáctico no encontrado con ID: " + id);
        }
        return resource;
    }

    public Reactivo findVisibleReactivo(Long id) {
        Reactivo reactivo = reactivoRepository.findActiveById(id)
                .orElseThrow(() -> reactivoNotFound(id));
        if (!canManage() && (!isVisible(reactivo.getTopic()) || !Reactivo.STATUS_ACTIVE.equals(reactivo.getStatus()))) {
            throw reactivoNotFound(id);
        }
        if (!canDisplay(reactivo.getLayout())) {
            throw reactivoNotFound(id);
        }
        return reactivo;
    }

    // ---------- Layouts por componentes: qué reactivos puede mostrar quien hace la petición ----------

    /**
     * Versión del catálogo de componentes de la app (encabezado X-Catalog-Version); null si no lo envía,
     * como las apps anteriores al constructor por componentes y la web. 400 si no es un entero positivo.
     */
    public Integer clientCatalogVersion() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (!(attributes instanceof ServletRequestAttributes servletAttributes)) {
            return null;
        }
        String raw = servletAttributes.getRequest().getHeader(CATALOG_VERSION_HEADER);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            int version = Integer.parseInt(raw.trim());
            if (version >= 1) {
                return version;
            }
        } catch (NumberFormatException ignored) {
            // cae al error de abajo
        }
        throw new BadRequestException(CATALOG_VERSION_HEADER + " debe ser un número entero positivo.");
    }

    /** La web (gestor sin X-Catalog-Version) ve los reactivos de todos los layouts, incluidos borradores. */
    public boolean showsAllLayouts() {
        return canManage() && clientCatalogVersion() == null;
    }

    /**
     * Layout clásico: siempre (los códigos actuales siguen funcionando). Layout por componentes: si la
     * petición viene de la web de un gestor, o si la app envía X-Catalog-Version mayor o igual a
     * catalogVersionMin y el layout está publicado. Una app sin el encabezado no lo recibe.
     */
    public boolean canDisplay(Layout layout) {
        if (!layout.isComponentBased()) {
            return true;
        }
        Integer clientVersion = clientCatalogVersion();
        if (clientVersion == null) {
            return canManage();
        }
        return layout.isPublished() && layout.getCatalogVersionMin() <= clientVersion;
    }

    /** Para quien no gestiona contenido: la unidad y su cuadernillo deben estar activos. */
    private static boolean isVisible(Unit unit) {
        return Boolean.TRUE.equals(unit.getStatus()) && Boolean.TRUE.equals(unit.getWorkbook().getStatus());
    }

    /** Para quien no gestiona contenido: el tema, su unidad y su cuadernillo deben estar activos. */
    private static boolean isVisible(Topic topic) {
        return Boolean.TRUE.equals(topic.getStatus()) && isVisible(topic.getUnit());
    }

    /** totalReactivos por tema, con el mismo criterio de visibilidad que GET /reactivos. */
    public Map<Long, Long> countReactivos(Collection<Long> topicIds) {
        if (isEmpty(topicIds)) {
            return Map.of();
        }
        return toCountMap(reactivoRepository.countByTopicIds(topicIds, canManage(), showsAllLayouts(), clientCatalogVersion()));
    }

    // ---------- Referencias dentro del body -> 400 (mismo criterio que los catálogos) ----------

    public Workbook requireWorkbookReference(Long id) {
        return workbookRepository.findActiveById(id)
                .orElseThrow(() -> new BadRequestException("El cuadernillo con ID " + id + " no existe."));
    }

    public Unit requireUnitReference(Long id) {
        return unitRepository.findActiveById(id)
                .orElseThrow(() -> new BadRequestException("La unidad con ID " + id + " no existe."));
    }

    public Topic requireTopicReference(Long id) {
        return topicRepository.findActiveById(id)
                .orElseThrow(() -> new BadRequestException("El tema con ID " + id + " no existe."));
    }

    // ---------- Utilidades ----------

    /** [id, conteo] de una consulta agrupada -> mapa id -> conteo. */
    public static Map<Long, Long> toCountMap(List<Object[]> rows) {
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : rows) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        return counts;
    }

    public static long countFor(Map<Long, Long> counts, Long id) {
        return counts.getOrDefault(id, 0L);
    }

    public static boolean isEmpty(Collection<?> values) {
        return values == null || values.isEmpty();
    }

    /** Campo opcional: cadena vacía o solo espacios se guarda como null. */
    public static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /**
     * Texto de búsqueda -> patrón LIKE en minúsculas. Escapa !, % y _ con '!' para que el usuario
     * busque esos caracteres de forma literal (la consulta declara ESCAPE '!').
     */
    public static String toLikePattern(String query) {
        String value = blankToNull(query);
        if (value == null) {
            return null;
        }
        String escaped = value.toLowerCase(Locale.ROOT)
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
        return "%" + escaped + "%";
    }

    private static ResourceNotFoundException reactivoNotFound(Long id) {
        return new ResourceNotFoundException("Reactivo no encontrado con ID: " + id);
    }

    private static ResourceNotFoundException workbookNotFound(Long id) {
        return new ResourceNotFoundException("Cuadernillo no encontrado con ID: " + id);
    }
}
