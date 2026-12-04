package com.aprendia.backend.feature.curriculum.dto;

import lombok.Builder;

import java.util.List;
import java.util.Map;

@Builder
public record LayoutResponseDTO(
    Long idLayout,
    Long idTipoLayout,
    String codigo,
    String nombre,
    String descripcion,
    String urlImagen,
    Map<String, Object> atributos,
    Boolean isActive,
    /** 1 en los layouts clásicos; en los por componentes, la versión de este registro. */
    Integer version,
    /** draft | published. Solo los publicados llegan a la app. */
    String estadoPublicacion,
    /** Null en los layouts clásicos. */
    String mecanica,
    Integer catalogVersionMin,
    List<Map<String, Object>> componentes,
    String createdAt,
    String updatedAt
) {}
