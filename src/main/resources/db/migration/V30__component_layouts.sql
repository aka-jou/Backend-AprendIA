-- Constructor de ejercicios por componentes (documento "Contrato Backend Resumido: Constructor de
-- Layouts por Componentes AprendIA", 3 de diciembre de 2026). Piloto con la mecánica "seleccion".
--
-- 1) component_catalogs: catálogo de piezas y mecánicas que genera la app móvil al publicar una versión.
--    Un catálogo publicado no se modifica: los cambios se suben como una versión nueva.
-- 2) layouts: un layout por componentes indica la mecánica, la versión mínima de catálogo que necesita
--    y la lista ordenada de componentes. Los layouts actuales (identify_family, spelling_name,
--    matching_7x7, image_linking_5x5, carousel_cards) quedan con mechanic NULL y siguen funcionando igual.
-- 3) Versiones de layout: (code, version) es único. Un layout por componentes en uso no se edita; se
--    crea otra versión con el mismo código. Cada reactivo apunta al registro de la versión que usa.

-- ---------------------------------------------------------------- catálogos de componentes
CREATE TABLE component_catalogs (
    id              BIGSERIAL   PRIMARY KEY,
    catalog_version INTEGER     NOT NULL,
    definition      JSONB       NOT NULL,
    created_at      TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by      VARCHAR(50) NOT NULL DEFAULT 'system',
    CONSTRAINT ux_component_catalogs_version UNIQUE (catalog_version),
    CONSTRAINT ck_component_catalogs_version CHECK (catalog_version >= 1),
    CONSTRAINT ck_component_catalogs_definition CHECK (jsonb_typeof(definition) = 'object')
);

-- ---------------------------------------------------------------- layouts por componentes
ALTER TABLE layouts
    ADD COLUMN mechanic            VARCHAR(50),
    ADD COLUMN version             INTEGER     NOT NULL DEFAULT 1,
    ADD COLUMN catalog_version_min INTEGER,
    ADD COLUMN components          JSONB,
    -- Los layouts existentes ya están en uso por la app: quedan publicados.
    ADD COLUMN publication_status  VARCHAR(10) NOT NULL DEFAULT 'published';

ALTER TABLE layouts
    ADD CONSTRAINT ck_layouts_version CHECK (version >= 1),
    ADD CONSTRAINT ck_layouts_publication_status CHECK (publication_status IN ('draft', 'published')),
    ADD CONSTRAINT ck_layouts_components CHECK (components IS NULL OR jsonb_typeof(components) = 'array'),
    -- Layout clásico: sin mecánica, componentes ni catálogo. Layout por componentes: los tres.
    ADD CONSTRAINT ck_layouts_component_definition CHECK (
        (mechanic IS NULL AND components IS NULL AND catalog_version_min IS NULL)
        OR (mechanic IS NOT NULL AND components IS NOT NULL AND catalog_version_min IS NOT NULL)),
    ADD CONSTRAINT fk_layouts_catalog_version FOREIGN KEY (catalog_version_min)
        REFERENCES component_catalogs (catalog_version);

-- El código deja de ser único por sí solo: cada versión de un layout es un registro con el mismo código.
ALTER TABLE layouts DROP CONSTRAINT ux_layouts_code;
ALTER TABLE layouts ADD CONSTRAINT ux_layouts_code_version UNIQUE (code, version);

CREATE INDEX idx_layouts_catalog_version ON layouts (catalog_version_min) WHERE mechanic IS NOT NULL;
