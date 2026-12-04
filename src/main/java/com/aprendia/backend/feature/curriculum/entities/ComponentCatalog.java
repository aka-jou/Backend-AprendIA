package com.aprendia.backend.feature.curriculum.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Versión del catálogo de componentes que genera la app móvil (tabla component_catalogs).
 * Un catálogo publicado no se modifica ni se borra: los cambios se suben como una versión nueva.
 */
@Entity
@Table(name = "component_catalogs")
@Getter
@Setter
@NoArgsConstructor
public class ComponentCatalog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "catalog_version", nullable = false, unique = true, updatable = false)
    private Integer catalogVersion;

    /** JSON completo tal como lo envió la app (catalogVersion, mecanicas, componentes y metadatos extra). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", nullable = false, updatable = false)
    private Map<String, Object> definition = new LinkedHashMap<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "created_by", length = 50, nullable = false, updatable = false)
    private String createdBy;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
