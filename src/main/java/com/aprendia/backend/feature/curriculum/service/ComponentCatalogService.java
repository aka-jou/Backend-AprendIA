package com.aprendia.backend.feature.curriculum.service;

import com.aprendia.backend.feature.curriculum.dto.ComponentCatalogResponseDTO;
import com.aprendia.backend.feature.curriculum.service.components.CatalogModel;

import java.util.List;
import java.util.Map;

public interface ComponentCatalogService {
    List<ComponentCatalogResponseDTO> getCatalogs();
    ComponentCatalogResponseDTO getLatest();
    ComponentCatalogResponseDTO getByVersion(Integer catalogVersion);
    ComponentCatalogResponseDTO createCatalog(Map<String, Object> catalog);

    /**
     * Catálogo para el editor web (GET /layout-catalog): {catalogVersion, mecanicas, componentes}.
     * Sin versión, la vigente (la más reciente). 404 si no existe.
     */
    Map<String, Object> getCatalogView(Integer catalogVersion);

    /** Catálogo de una versión para validar layouts; 400 si no existe. */
    CatalogModel requireModel(Integer catalogVersion);
}
