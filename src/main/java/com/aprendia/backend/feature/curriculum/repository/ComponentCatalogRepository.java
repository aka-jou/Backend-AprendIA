package com.aprendia.backend.feature.curriculum.repository;

import com.aprendia.backend.feature.curriculum.entities.ComponentCatalog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ComponentCatalogRepository extends JpaRepository<ComponentCatalog, Long> {

    Optional<ComponentCatalog> findByCatalogVersion(Integer catalogVersion);

    Optional<ComponentCatalog> findTopByOrderByCatalogVersionDesc();

    List<ComponentCatalog> findAllByOrderByCatalogVersionAsc();
}
