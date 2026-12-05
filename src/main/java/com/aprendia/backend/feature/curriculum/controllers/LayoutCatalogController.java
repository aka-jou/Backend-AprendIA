package com.aprendia.backend.feature.curriculum.controllers;

import com.aprendia.backend.common.response.ApiMessage;
import com.aprendia.backend.feature.curriculum.service.ComponentCatalogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Catálogo de mecánicas, roles y piezas que soporta la app móvil, en la forma que consume el editor web del
 * constructor de layouts por componentes. Lee los mismos catálogos que /component-catalogs.
 */
@RestController
@RequestMapping("/v1/layout-catalog")
@Tag(name = "Catálogo de layouts", description = "Mecánicas, roles y piezas que la app móvil sabe mostrar, para el "
        + "editor web de layouts por componentes. Cualquier usuario autenticado (igual que GET /layouts).")
public class LayoutCatalogController {

    @Autowired
    private ComponentCatalogService catalogService;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @ApiMessage("Catálogo de layouts obtenido exitosamente.")
    @Operation(summary = "Catálogo vigente o de una versión",
            description = "Respuesta: {catalogVersion, mecanicas: [{id, roles: {rol: {min, max, tipos}}}], "
                    + "componentes: [{tipo, estilo: {propiedad: [valores]}}]}. Sin version devuelve la más reciente. "
                    + "404 si la versión no existe o todavía no hay catálogo; 400 si version no es un entero positivo.")
    public ResponseEntity<Map<String, Object>> get(
            @Parameter(description = "Versión del catálogo; si se omite, la vigente")
            @RequestParam(required = false) Integer version) {
        return ResponseEntity.ok(catalogService.getCatalogView(version));
    }
}
