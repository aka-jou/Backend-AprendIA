package com.aprendia.backend.feature.curriculum.service;

import com.aprendia.backend.feature.curriculum.dto.LayoutRequestDTO;
import com.aprendia.backend.feature.curriculum.dto.LayoutResponseDTO;

import java.util.List;

public interface LayoutService {
    List<LayoutResponseDTO> getLayouts(Long idTipoLayout, Boolean isActive);
    LayoutResponseDTO getLayout(Long id);
    LayoutResponseDTO createLayout(LayoutRequestDTO request);
    LayoutResponseDTO updateLayout(Long id, LayoutRequestDTO request);
    LayoutResponseDTO updateStatus(Long id, boolean activo);
    void deleteLayout(Long id);

    /** Nueva versión de un layout por componentes (mismo código, version + 1, en borrador). */
    LayoutResponseDTO createVersion(Long id, LayoutRequestDTO request);

    /** draft -> published: a partir de aquí la app puede recibir los reactivos que lo usan. */
    LayoutResponseDTO publish(Long id);
}
