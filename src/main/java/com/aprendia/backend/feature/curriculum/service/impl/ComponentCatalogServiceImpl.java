package com.aprendia.backend.feature.curriculum.service.impl;

import com.aprendia.backend.common.security.CurrentUser;
import com.aprendia.backend.common.util.DateFormats;
import com.aprendia.backend.exception.BadRequestException;
import com.aprendia.backend.exception.ConflictException;
import com.aprendia.backend.exception.ResourceNotFoundException;
import com.aprendia.backend.feature.curriculum.dto.ComponentCatalogResponseDTO;
import com.aprendia.backend.feature.curriculum.entities.ComponentCatalog;
import com.aprendia.backend.feature.curriculum.repository.ComponentCatalogRepository;
import com.aprendia.backend.feature.curriculum.service.ComponentCatalogService;
import com.aprendia.backend.feature.curriculum.service.components.CatalogModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Catálogos de componentes. La app genera el catálogo al publicar una versión y un ADMINISTRADOR lo
 * sube. Cada versión es inmutable y debe conservar todo lo de la versión anterior (CatalogModel#checkExtends).
 */
@Service
public class ComponentCatalogServiceImpl implements ComponentCatalogService {

    @Autowired
    private ComponentCatalogRepository catalogRepository;

    @Override
    @Transactional(readOnly = true)
    public List<ComponentCatalogResponseDTO> getCatalogs() {
        return catalogRepository.findAllByOrderByCatalogVersionAsc().stream()
                .map(ComponentCatalogServiceImpl::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ComponentCatalogResponseDTO getLatest() {
        return catalogRepository.findTopByOrderByCatalogVersionDesc()
                .map(ComponentCatalogServiceImpl::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Todavía no hay catálogos de componentes. Súbalo con POST /component-catalogs."));
    }

    @Override
    @Transactional(readOnly = true)
    public ComponentCatalogResponseDTO getByVersion(Integer catalogVersion) {
        return catalogRepository.findByCatalogVersion(catalogVersion)
                .map(ComponentCatalogServiceImpl::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Catálogo de componentes no encontrado con versión: " + catalogVersion));
    }

    @Override
    @Transactional
    public ComponentCatalogResponseDTO createCatalog(Map<String, Object> catalog) {
        CatalogModel model = CatalogModel.parse(catalog);
        if (catalogRepository.findByCatalogVersion(model.version()).isPresent()) {
            throw new ConflictException("Ya existe el catálogo versión " + model.version()
                    + ". Un catálogo publicado no se modifica: suba los cambios como una versión nueva.");
        }
        Optional<ComponentCatalog> latest = catalogRepository.findTopByOrderByCatalogVersionDesc();
        if (latest.isPresent()) {
            int latestVersion = latest.get().getCatalogVersion();
            if (model.version() < latestVersion) {
                throw new BadRequestException("catalogVersion (" + model.version()
                        + ") debe ser mayor que la última versión publicada (" + latestVersion + ").");
            }
            model.checkExtends(CatalogModel.parse(latest.get().getDefinition()));
        }

        ComponentCatalog entity = new ComponentCatalog();
        entity.setCatalogVersion(model.version());
        entity.setDefinition(new LinkedHashMap<>(catalog));
        entity.setCreatedBy(CurrentUser.username());
        return toResponse(catalogRepository.save(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> getCatalogView(Integer catalogVersion) {
        if (catalogVersion != null && catalogVersion < 1) {
            throw new BadRequestException("version debe ser un entero mayor o igual a 1.");
        }
        ComponentCatalog catalog = (catalogVersion == null
                ? catalogRepository.findTopByOrderByCatalogVersionDesc()
                : catalogRepository.findByCatalogVersion(catalogVersion))
                .orElseThrow(() -> new ResourceNotFoundException(catalogVersion == null
                        ? "Todavía no hay catálogo de componentes. Un ADMINISTRADOR lo sube con POST /component-catalogs."
                        : "Catálogo de componentes no encontrado con versión: " + catalogVersion));
        return CatalogModel.parse(catalog.getDefinition()).toView();
    }

    @Override
    @Transactional(readOnly = true)
    public CatalogModel requireModel(Integer catalogVersion) {
        ComponentCatalog catalog = catalogRepository.findByCatalogVersion(catalogVersion)
                .orElseThrow(() -> new BadRequestException("catalogVersionMin: no existe el catálogo de componentes versión "
                        + catalogVersion + "."));
        return CatalogModel.parse(catalog.getDefinition());
    }

    private static ComponentCatalogResponseDTO toResponse(ComponentCatalog catalog) {
        return ComponentCatalogResponseDTO.builder()
                .catalogVersion(catalog.getCatalogVersion())
                .catalogo(catalog.getDefinition())
                .createdAt(DateFormats.isoInstant(catalog.getCreatedAt()))
                .createdBy(catalog.getCreatedBy())
                .build();
    }
}
