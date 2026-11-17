package com.simreports.actividad;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ActividadRepository extends JpaRepository<Actividad, Long> {

    /** La más reciente primero; {@code null} en un filtro = sin filtrar. */
    @Query("""
            select a from Actividad a
            where (:usuarioId is null or a.usuarioId = :usuarioId)
              and (:tipo is null or a.tipo = :tipo)
            order by a.fecha desc, a.id desc""")
    Page<Actividad> buscar(@Param("usuarioId") Long usuarioId, @Param("tipo") TipoActividad tipo, Pageable pagina);
}
