package com.aprendia.backend.feature.curriculum.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Plantilla interactiva (layout del diagrama). {@code code} es el templateType que usan el frontend
 * y la app móvil; lo comparten recursos, reactivos y ejercicios.
 *
 * Hay dos clases de layout:
 * - Clásico (mechanic null): la app lo abre por su código (identify_family, spelling_name, matching_7x7,
 *   image_linking_5x5, carousel_cards). Sin cambios.
 * - Por componentes (mechanic con valor): indica la mecánica de la app, la versión mínima del catálogo
 *   de componentes que necesita y la lista ordenada de componentes. Cada versión es un registro con el
 *   mismo código; (code, version) es único. Solo los publicados llegan a la app.
 */
@Entity
@Table(name = "layouts")
@Getter
@Setter
@NoArgsConstructor
public class Layout {

    public static final String DRAFT = "draft";
    public static final String PUBLISHED = "published";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "layout_type_id", nullable = false)
    private LayoutType layoutType;

    /** Único junto con version (constraint ux_layouts_code_version). */
    @Column(length = 50, nullable = false)
    private String code;

    /** Versión del layout: 1 en los clásicos; en los por componentes, una por cada cambio a un layout en uso. */
    @Column(nullable = false)
    private Integer version = 1;

    /** Mecánica de la app (ej. seleccion). Null en los layouts clásicos. */
    @Column(length = 50)
    private String mechanic;

    /** Versión mínima del catálogo de componentes que debe tener la app para mostrar este layout. */
    @Column(name = "catalog_version_min")
    private Integer catalogVersionMin;

    /** Componentes en orden de pantalla: [{id, tipo, rol, campo, estilo}]. Columna JSONB. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private List<Map<String, Object>> components;

    /** draft | published. Los layouts clásicos existentes quedaron como published. */
    @Column(name = "publication_status", length = 10, nullable = false)
    private String publicationStatus = PUBLISHED;

    @Column(length = 150, nullable = false)
    private String name;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String description;

    @Column(name = "image_url", length = 1000)
    private String imageUrl;

    /** Parámetros propios de la plantilla (ej. optionsCount, pairsCount). Columna JSONB. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", nullable = false)
    private Map<String, Object> attributes = new LinkedHashMap<>();

    @Column(name = "is_active", nullable = false)
    private Boolean active = Boolean.TRUE;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    /** true si es un layout por componentes (tiene mecánica). */
    public boolean isComponentBased() {
        return mechanic != null;
    }

    public boolean isPublished() {
        return PUBLISHED.equals(publicationStatus);
    }
}
