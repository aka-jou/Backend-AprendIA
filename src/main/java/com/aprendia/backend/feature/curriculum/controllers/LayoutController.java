package com.aprendia.backend.feature.curriculum.controllers;

import com.aprendia.backend.common.dto.ApiResponse;
import com.aprendia.backend.common.dto.StatusRequestDTO;
import com.aprendia.backend.common.logging.Auditable;
import com.aprendia.backend.common.response.ApiMessage;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import com.aprendia.backend.feature.curriculum.dto.LayoutRequestDTO;
import com.aprendia.backend.feature.curriculum.dto.LayoutResponseDTO;
import com.aprendia.backend.feature.curriculum.service.LayoutService;

@RestController
@RequestMapping("/v1/layouts")
@Tag(name = "Layouts", description = "Plantillas interactivas que usan recursos, reactivos y ejercicios (Módulo 2). "
        + "Lectura: cualquier usuario autenticado. Escritura: ADMINISTRADOR y ASESOR_PEDAGOGICO.")
public class LayoutController {

    private static final String MANAGE = "hasAnyRole('ADMINISTRADOR', 'ASESOR_PEDAGOGICO')";

    @Autowired
    private LayoutService layoutService;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @ApiMessage("Layouts obtenidos exitosamente.")
    @Operation(summary = "Listar layouts", description = "Filtros opcionales: idTipoLayout e isActive. Ordenado por ID.")
    public ResponseEntity<List<LayoutResponseDTO>> getAll(
            @Parameter(description = "Filtra por tipo de layout") @RequestParam(required = false) Long idTipoLayout,
            @Parameter(description = "true: solo habilitados; false: solo deshabilitados") @RequestParam(required = false) Boolean isActive) {
        return ResponseEntity.ok(layoutService.getLayouts(idTipoLayout, isActive));
    }

    @GetMapping("/{idLayout}")
    @PreAuthorize("isAuthenticated()")
    @ApiMessage("Layout obtenido exitosamente.")
    @Operation(summary = "Detalle de un layout")
    public ResponseEntity<LayoutResponseDTO> getById(@PathVariable Long idLayout) {
        return ResponseEntity.ok(layoutService.getLayout(idLayout));
    }

    @PostMapping
    @PreAuthorize(MANAGE)
    @ApiMessage("Layout registrado exitosamente.")
    @Operation(summary = "Crear layout", description = "codigo es único (409 si ya existe). 400 si idTipoLayout no existe. "
            + "Con mecanica, catalogVersionMin y componentes (en el nivel superior o dentro de atributos, como los envía "
            + "la web) se crea un layout por componentes: se valida contra ese catálogo (GET /layout-catalog) y queda en "
            + "borrador (estadoPublicacion=draft) hasta publicarlo. 400 si falta una pieza obligatoria de la mecánica o "
            + "llega una pieza, rol o estilo que el catálogo no tiene. atributos.version lo asigna el servidor.")
    public ResponseEntity<LayoutResponseDTO> create(@Valid @RequestBody LayoutRequestDTO request) {
        return new ResponseEntity<>(layoutService.createLayout(request), HttpStatus.CREATED);
    }

    @PutMapping("/{idLayout}")
    @PreAuthorize(MANAGE)
    @ApiMessage("Layout actualizado exitosamente.")
    @Operation(summary = "Actualizar layout", description = "Un layout por componentes que ya usan reactivos no se edita "
            + "(409): se crea otra versión con POST /layouts/{idLayout}/versions. Su codigo y su clase (clásico o por "
            + "componentes) no cambian. La definición se acepta en el nivel superior o dentro de atributos, con las "
            + "mismas validaciones que el alta.")
    public ResponseEntity<LayoutResponseDTO> update(@PathVariable Long idLayout, @Valid @RequestBody LayoutRequestDTO request) {
        return ResponseEntity.ok(layoutService.updateLayout(idLayout, request));
    }

    @PostMapping("/{idLayout}/versions")
    @PreAuthorize(MANAGE)
    @Auditable(action = "CREATE_VERSION", resource = "layouts")
    @ApiMessage("Versión del layout registrada exitosamente.")
    @Operation(summary = "Crear versión de un layout por componentes",
            description = "Mismo body que POST /layouts, con el mismo codigo. Crea un registro nuevo con version + 1 "
                    + "en borrador; los reactivos existentes conservan la versión que usan. 400 si el layout es clásico.")
    public ResponseEntity<LayoutResponseDTO> createVersion(@PathVariable Long idLayout, @Valid @RequestBody LayoutRequestDTO request) {
        return new ResponseEntity<>(layoutService.createVersion(idLayout, request), HttpStatus.CREATED);
    }

    @PatchMapping("/{idLayout}/publish")
    @PreAuthorize(MANAGE)
    @Auditable(action = "PUBLISH", resource = "layouts")
    @ApiMessage("Layout publicado exitosamente.")
    @Operation(summary = "Publicar layout", description = "Sin body. Cambia estadoPublicacion a published: desde ese momento "
            + "la app (con X-Catalog-Version >= catalogVersionMin) recibe los reactivos que lo usan. Si ya está publicado "
            + "no hace nada.")
    public ResponseEntity<LayoutResponseDTO> publish(@PathVariable Long idLayout) {
        return ResponseEntity.ok(layoutService.publish(idLayout));
    }

    @PatchMapping("/{idLayout}/status")
    @PreAuthorize(MANAGE)
    @ApiMessage("Estatus del layout actualizado exitosamente.")
    @Operation(summary = "Habilitar o deshabilitar layout", description = "Body: {\"isActive\": boolean} (también acepta activo o status).")
    public ResponseEntity<LayoutResponseDTO> updateStatus(@PathVariable Long idLayout, @Valid @RequestBody StatusRequestDTO request) {
        return ResponseEntity.ok(layoutService.updateStatus(idLayout, request.activo()));
    }

    @DeleteMapping("/{idLayout}")
    @PreAuthorize(MANAGE)
    @Operation(summary = "Eliminar layout", description = "409 si lo usan recursos o reactivos: en ese caso se desactiva con isActive=false.")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Long idLayout) {
        layoutService.deleteLayout(idLayout);
        return ResponseEntity.ok(ApiResponse.ok(null, "Layout eliminado exitosamente."));
    }
}
