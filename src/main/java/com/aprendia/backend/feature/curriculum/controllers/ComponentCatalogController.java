package com.aprendia.backend.feature.curriculum.controllers;

import com.aprendia.backend.common.logging.Auditable;
import com.aprendia.backend.common.response.ApiMessage;
import com.aprendia.backend.feature.curriculum.dto.ComponentCatalogResponseDTO;
import com.aprendia.backend.feature.curriculum.service.ComponentCatalogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/v1/component-catalogs")
@Tag(name = "Catálogo de componentes", description = "Piezas, estilos y mecánicas que la app móvil sabe mostrar "
        + "(constructor de layouts por componentes). Lectura: cualquier usuario autenticado. Alta: ADMINISTRADOR.")
public class ComponentCatalogController {

    @Autowired
    private ComponentCatalogService catalogService;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @ApiMessage("Catálogos de componentes obtenidos exitosamente.")
    @Operation(summary = "Listar versiones del catálogo", description = "Ordenadas de la más antigua a la más reciente.")
    public ResponseEntity<List<ComponentCatalogResponseDTO>> getAll() {
        return ResponseEntity.ok(catalogService.getCatalogs());
    }

    @GetMapping("/latest")
    @PreAuthorize("isAuthenticated()")
    @ApiMessage("Catálogo de componentes obtenido exitosamente.")
    @Operation(summary = "Última versión del catálogo", description = "La que usa la web para limitar las opciones del editor. "
            + "404 si todavía no se ha subido ninguno.")
    public ResponseEntity<ComponentCatalogResponseDTO> getLatest() {
        return ResponseEntity.ok(catalogService.getLatest());
    }

    @GetMapping("/{catalogVersion}")
    @PreAuthorize("isAuthenticated()")
    @ApiMessage("Catálogo de componentes obtenido exitosamente.")
    @Operation(summary = "Catálogo de una versión")
    public ResponseEntity<ComponentCatalogResponseDTO> getByVersion(@PathVariable Integer catalogVersion) {
        return ResponseEntity.ok(catalogService.getByVersion(catalogVersion));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @Auditable(action = "CATALOG_PUBLISH", resource = "component-catalogs")
    @ApiMessage("Catálogo de componentes registrado exitosamente.")
    @Operation(summary = "Subir una versión del catálogo",
            description = "Body: el JSON que genera la app ({catalogVersion, mecanicas, componentes}). La versión debe ser "
                    + "mayor que la última y conservar todas sus mecánicas, roles (mismo min y max), piezas y valores de "
                    + "estilo; se pueden agregar nuevos. 409 si la versión ya existe: un catálogo publicado no se modifica.")
    public ResponseEntity<ComponentCatalogResponseDTO> create(@RequestBody Map<String, Object> catalog) {
        return new ResponseEntity<>(catalogService.createCatalog(catalog), HttpStatus.CREATED);
    }
}
