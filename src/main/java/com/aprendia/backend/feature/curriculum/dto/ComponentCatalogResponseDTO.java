package com.aprendia.backend.feature.curriculum.dto;

import lombok.Builder;

import java.util.Map;

/** Versión del catálogo de componentes: el JSON completo que subió la app en "catalogo". */
@Builder
public record ComponentCatalogResponseDTO(
    Integer catalogVersion,
    Map<String, Object> catalogo,
    String createdAt,
    String createdBy
) {}
