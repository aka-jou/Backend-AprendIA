-- Catálogo de componentes versión 1 (piloto, mecánica "seleccion"), con el contenido que el editor web
-- espera de GET /api/v1/layout-catalog. Sin este registro el endpoint responde 404 hasta que un
-- ADMINISTRADOR suba el catálogo con POST /component-catalogs.
--
-- Si la versión 1 ya se subió por la API, se conserva: un catálogo publicado no se modifica.
-- Las versiones siguientes las genera la app y se suben por la API (deben conservar todo lo de esta).

INSERT INTO component_catalogs (catalog_version, definition, created_by)
VALUES (1, '{
  "catalogVersion": 1,
  "mecanicas": [
    {
      "id": "seleccion",
      "roles": {
        "pregunta":  { "min": 1, "max": 1, "tipos": ["texto"] },
        "estimulo":  { "min": 0, "max": 1, "tipos": ["imagen"] },
        "respuesta": { "min": 1, "max": 1, "tipos": ["opcion"] }
      }
    }
  ],
  "componentes": [
    { "tipo": "texto",  "estilo": { "tamano": ["mediano", "grande"] } },
    { "tipo": "imagen", "estilo": { "ancho": ["1/1"], "proporcion": ["16:9", "1:1"] } },
    { "tipo": "opcion", "estilo": { "ancho": ["1/2", "1/1"] } }
  ]
}'::jsonb, 'system')
ON CONFLICT (catalog_version) DO NOTHING;
