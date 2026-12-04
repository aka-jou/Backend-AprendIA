package com.aprendia.backend.feature.curriculum.repository;

import com.aprendia.backend.feature.curriculum.entities.Reactivo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ReactivoRepository extends JpaRepository<Reactivo, Long> {

    @Query("""
            select r from Reactivo r join fetch r.layout join fetch r.topic t join fetch t.unit u join fetch u.workbook w
            where r.id = :id and r.deletedAt is null and t.deletedAt is null and u.deletedAt is null and w.deletedAt is null
            """)
    Optional<Reactivo> findActiveById(@Param("id") Long id);

    /**
     * GET /reactivos; topicId opcional. Sin permisos de gestión solo se ven reactivos con
     * status = active de cuadernillos, unidades y temas activos.
     *
     * Layouts por componentes (CurriculumSupport#canDisplay): con allLayouts = false solo se incluyen los
     * reactivos de layouts clásicos y los de layouts por componentes publicados cuya catalogVersionMin
     * sea menor o igual a la versión de catálogo de la app (catalogVersion; null = app sin catálogo).
     */
    @Query("""
            select r from Reactivo r join fetch r.layout l join fetch r.topic t join t.unit u join u.workbook w
            where r.deletedAt is null and t.deletedAt is null and u.deletedAt is null and w.deletedAt is null
              and (:topicId is null or t.id = :topicId)
              and (:canManage = true or (w.status = true and u.status = true and t.status = true and r.status = 'active'))
              and (:allLayouts = true or l.mechanic is null
                   or (:catalogVersion is not null and l.publicationStatus = 'published' and l.catalogVersionMin <= :catalogVersion))
            order by t.id, r.id
            """)
    List<Reactivo> search(@Param("topicId") Long topicId, @Param("canManage") boolean canManage,
                          @Param("allLayouts") boolean allLayouts, @Param("catalogVersion") Integer catalogVersion);

    /**
     * totalReactivos por tema: [topicId, conteo]. Sin permisos de gestión solo cuentan los activos.
     * Mismo filtro de layouts por componentes que search.
     */
    @Query("""
            select r.topic.id, count(r) from Reactivo r join r.layout l
            where r.topic.id in :topicIds and r.deletedAt is null
              and (:canManage = true or r.status = 'active')
              and (:allLayouts = true or l.mechanic is null
                   or (:catalogVersion is not null and l.publicationStatus = 'published' and l.catalogVersionMin <= :catalogVersion))
            group by r.topic.id
            """)
    List<Object[]> countByTopicIds(@Param("topicIds") Collection<Long> topicIds, @Param("canManage") boolean canManage,
                                   @Param("allLayouts") boolean allLayouts, @Param("catalogVersion") Integer catalogVersion);

    boolean existsByLayoutId(Long layoutId);

    /**
     * Baja lógica de un reactivo, o de los reactivos de un tema, una unidad o un cuadernillo.
     * Solo uno de los cuatro identificadores viene con valor; los demás llegan en null.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Reactivo r set r.deletedAt = :now, r.deletedBy = :username, r.updatedAt = :now, r.updatedBy = :username
            where r.deletedAt is null
              and (r.id = :reactivoId
                   or r.topic.id = :topicId
                   or r.topic.id in (select t.id from Topic t where t.unit.id = :unitId)
                   or r.topic.id in (select t.id from Topic t where t.unit.workbook.id = :workbookId))
            """)
    int softDelete(@Param("reactivoId") Long reactivoId, @Param("topicId") Long topicId,
                   @Param("unitId") Long unitId, @Param("workbookId") Long workbookId,
                   @Param("now") LocalDateTime now, @Param("username") String username);
}
