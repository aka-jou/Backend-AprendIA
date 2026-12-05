package com.aprendia.backend.feature.curriculum.service.impl;

import com.aprendia.backend.common.util.DateFormats;
import com.aprendia.backend.exception.BadRequestException;
import com.aprendia.backend.exception.ConflictException;
import com.aprendia.backend.exception.ResourceNotFoundException;
import com.aprendia.backend.feature.curriculum.dto.LayoutRequestDTO;
import com.aprendia.backend.feature.curriculum.dto.LayoutResponseDTO;
import com.aprendia.backend.feature.curriculum.entities.Layout;
import com.aprendia.backend.feature.curriculum.repository.LayoutRepository;
import com.aprendia.backend.feature.curriculum.repository.LayoutTypeRepository;
import com.aprendia.backend.feature.curriculum.repository.LearningResourceRepository;
import com.aprendia.backend.feature.curriculum.repository.ReactivoRepository;
import com.aprendia.backend.feature.curriculum.service.ComponentCatalogService;
import com.aprendia.backend.feature.curriculum.service.CurriculumSupport;
import com.aprendia.backend.feature.curriculum.service.LayoutService;
import com.aprendia.backend.feature.curriculum.service.components.CatalogModel;
import com.aprendia.backend.feature.curriculum.service.components.ComponentLayoutRules;
import com.aprendia.backend.feature.curriculum.service.components.LayoutDefinition;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Layouts clásicos y layouts por componentes.
 *
 * Layout por componentes (body con mecanica, en el nivel superior o dentro de atributos; ver LayoutDefinition):
 * - Se valida contra el catálogo catalogVersionMin: mecánica, piezas, roles (min/max), campos y estilos.
 * - Se crea en borrador (draft) y se publica con PATCH /layouts/{id}/publish; solo los publicados
 *   llegan a la app.
 * - Si ya lo usa algún reactivo no se edita: se crea otra versión con POST /layouts/{id}/versions
 *   (mismo código, version + 1). Los reactivos existentes siguen con la versión que tenían.
 *
 * Layout clásico (body sin mecanica): mismo comportamiento que antes de este cambio.
 */
@Service
public class LayoutServiceImpl implements LayoutService {

    @Autowired
    private LayoutRepository layoutRepository;

    @Autowired
    private LayoutTypeRepository layoutTypeRepository;

    @Autowired
    private LearningResourceRepository learningResourceRepository;

    @Autowired
    private ReactivoRepository reactivoRepository;

    @Autowired
    private ComponentCatalogService catalogService;

    @Override
    @Transactional(readOnly = true)
    public List<LayoutResponseDTO> getLayouts(Long idTipoLayout, Boolean isActive) {
        return layoutRepository.search(idTipoLayout, isActive).stream().map(LayoutServiceImpl::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public LayoutResponseDTO getLayout(Long id) {
        return toResponse(findOrThrow(id));
    }

    @Override
    @Transactional
    public LayoutResponseDTO createLayout(LayoutRequestDTO request) {
        String code = request.codigo().trim();
        layoutRepository.findFirstByCodeOrderByVersionDesc(code).ifPresent(existing -> {
            String hint = existing.isComponentBased()
                    ? " Para cambiarlo cree una versión nueva con POST /layouts/" + existing.getId() + "/versions."
                    : "";
            throw new ConflictException("Ya existe un layout con el código '" + code + "'." + hint);
        });
        LayoutDefinition definition = definitionOf(request);
        Layout layout = new Layout();
        apply(layout, request, definition);
        applyDefinition(layout, definition);
        layout.setVersion(1);
        layout.setPublicationStatus(layout.isComponentBased() ? Layout.DRAFT : Layout.PUBLISHED);
        return toResponse(layoutRepository.save(layout));
    }

    @Override
    @Transactional
    public LayoutResponseDTO updateLayout(Long id, LayoutRequestDTO request) {
        Layout layout = findOrThrow(id);
        String code = request.codigo().trim();
        LayoutDefinition definition = definitionOf(request);
        if (layout.isComponentBased()) {
            if (!definition.isComponentBased()) {
                throw new BadRequestException("mecanica es obligatoria: el layout " + id + " es un layout por componentes.");
            }
            if (!code.equals(layout.getCode())) {
                throw new BadRequestException("codigo no se puede cambiar en un layout por componentes: sus versiones "
                        + "comparten el código '" + layout.getCode() + "'.");
            }
            if (reactivoRepository.existsByLayoutId(id)) {
                throw new ConflictException("El layout '" + layout.getCode() + "' versión " + layout.getVersion()
                        + " está en uso por reactivos y no se edita. Cree una versión nueva con POST /layouts/" + id + "/versions.");
            }
        } else {
            if (definition.isComponentBased()) {
                throw new BadRequestException("El layout " + id + " es un layout clásico y no admite mecanica. "
                        + "Para un layout por componentes use POST /layouts.");
            }
            if (layoutRepository.existsByCodeAndIdNot(code, id)) {
                throw new ConflictException("Ya existe un layout con el código '" + code + "'.");
            }
        }
        apply(layout, request, definition);
        applyDefinition(layout, definition);
        return toResponse(layoutRepository.saveAndFlush(layout));
    }

    @Override
    @Transactional
    public LayoutResponseDTO createVersion(Long id, LayoutRequestDTO request) {
        Layout source = findOrThrow(id);
        if (!source.isComponentBased()) {
            throw new BadRequestException("Solo los layouts por componentes tienen versiones; el layout " + id
                    + " es clásico y se edita con PUT /layouts/" + id + ".");
        }
        if (!request.codigo().trim().equals(source.getCode())) {
            throw new BadRequestException("codigo debe ser '" + source.getCode() + "': una versión conserva el código del layout.");
        }
        LayoutDefinition definition = definitionOf(request);
        if (!definition.isComponentBased()) {
            throw new BadRequestException("mecanica es obligatoria en una versión de un layout por componentes.");
        }
        int nextVersion = layoutRepository.findFirstByCodeOrderByVersionDesc(source.getCode())
                .map(Layout::getVersion)
                .orElse(source.getVersion()) + 1;

        Layout layout = new Layout();
        apply(layout, request, definition);
        applyDefinition(layout, definition);
        layout.setVersion(nextVersion);
        layout.setPublicationStatus(Layout.DRAFT);
        return toResponse(layoutRepository.save(layout));
    }

    @Override
    @Transactional
    public LayoutResponseDTO publish(Long id) {
        Layout layout = findOrThrow(id);
        if (!layout.isPublished()) {
            layout.setPublicationStatus(Layout.PUBLISHED);
            layout = layoutRepository.saveAndFlush(layout);
        }
        return toResponse(layout);
    }

    @Override
    @Transactional
    public LayoutResponseDTO updateStatus(Long id, boolean activo) {
        Layout layout = findOrThrow(id);
        layout.setActive(activo);
        return toResponse(layoutRepository.saveAndFlush(layout));
    }

    /** Borrado físico si nadie lo usa; si lo usan recursos o reactivos se pide desactivarlo. */
    @Override
    @Transactional
    public void deleteLayout(Long id) {
        Layout layout = findOrThrow(id);
        if (learningResourceRepository.existsByLayoutId(Math.toIntExact(id)) || reactivoRepository.existsByLayoutId(id)) {
            throw new ConflictException("No se puede eliminar el layout porque lo usan recursos o reactivos. "
                    + "Desactívelo con PATCH /layouts/" + id + "/status.");
        }
        layoutRepository.delete(layout);
    }

    private Layout findOrThrow(Long id) {
        return layoutRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Layout no encontrado con ID: " + id));
    }

    private static LayoutDefinition definitionOf(LayoutRequestDTO request) {
        return LayoutDefinition.resolve(request.mecanica(), request.catalogVersionMin(), request.componentes(),
                request.atributos());
    }

    /**
     * En un layout por componentes, atributos se guarda sin version, catalogVersionMin, mecanica y componentes:
     * esos valores viven en sus columnas y se vuelven a poner en atributos al responder (toResponse).
     */
    private void apply(Layout layout, LayoutRequestDTO request, LayoutDefinition definition) {
        layout.setLayoutType(layoutTypeRepository.findById(request.idTipoLayout())
                .orElseThrow(() -> new BadRequestException("El tipo de layout con ID " + request.idTipoLayout() + " no existe.")));
        layout.setCode(request.codigo().trim());
        layout.setName(request.nombre().trim());
        layout.setDescription(request.descripcion().trim());
        layout.setImageUrl(CurriculumSupport.blankToNull(request.urlImagen()));
        layout.setAttributes(definition.isComponentBased()
                ? LayoutDefinition.withoutDefinition(request.atributos())
                : new LinkedHashMap<>(request.atributos()));
        layout.setActive(request.isActive());
    }

    /**
     * Sin mecanica: layout clásico, sin catálogo ni componentes. Con mecanica: catalogVersionMin y
     * componentes son obligatorios y se validan contra ese catálogo.
     */
    private void applyDefinition(Layout layout, LayoutDefinition definition) {
        String prefix = definition.errorPrefix();
        if (!definition.isComponentBased()) {
            if (definition.catalogVersionMin() != null
                    || (definition.components() != null && !definition.components().isEmpty())) {
                throw new BadRequestException(prefix + "catalogVersionMin y " + prefix + "componentes solo aplican a "
                        + "layouts por componentes: indique también " + prefix + "mecanica.");
            }
            layout.setMechanic(null);
            layout.setCatalogVersionMin(null);
            layout.setComponents(null);
            return;
        }
        if (definition.catalogVersionMin() == null) {
            throw new BadRequestException(prefix + "catalogVersionMin es obligatorio en un layout por componentes.");
        }
        CatalogModel catalog = catalogService.requireModel(definition.catalogVersionMin());
        List<Map<String, Object>> components = ComponentLayoutRules.validate(catalog, definition.mechanic(),
                definition.components(), prefix);
        layout.setMechanic(definition.mechanic());
        layout.setCatalogVersionMin(definition.catalogVersionMin());
        layout.setComponents(components);
    }

    /**
     * atributos de la respuesta. En un layout por componentes incluye version, catalogVersionMin, mecanica y
     * componentes (la forma en que los envía el editor web); los mismos valores van también en el nivel superior.
     */
    private static Map<String, Object> attributesOf(Layout layout) {
        Map<String, Object> attributes = new LinkedHashMap<>(layout.getAttributes() == null ? Map.of() : layout.getAttributes());
        if (layout.isComponentBased()) {
            attributes.put("version", layout.getVersion());
            attributes.put("catalogVersionMin", layout.getCatalogVersionMin());
            attributes.put("mecanica", layout.getMechanic());
            attributes.put("componentes", layout.getComponents());
        }
        return attributes;
    }

    private static LayoutResponseDTO toResponse(Layout layout) {
        return LayoutResponseDTO.builder()
                .idLayout(layout.getId())
                .idTipoLayout(layout.getLayoutType().getId())
                .codigo(layout.getCode())
                .nombre(layout.getName())
                .descripcion(layout.getDescription())
                .urlImagen(layout.getImageUrl())
                .atributos(attributesOf(layout))
                .isActive(layout.getActive())
                .version(layout.getVersion())
                .estadoPublicacion(layout.getPublicationStatus())
                .mecanica(layout.getMechanic())
                .catalogVersionMin(layout.getCatalogVersionMin())
                .componentes(layout.getComponents())
                .createdAt(DateFormats.isoInstant(layout.getCreatedAt()))
                .updatedAt(DateFormats.isoInstant(layout.getUpdatedAt()))
                .build();
    }
}
