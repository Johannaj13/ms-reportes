package itch.tpw.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "reportes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Reporte {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tipo_reporte", nullable = false)
    private String tipoReporte; 

    @Column(name = "parametros_filtro", columnDefinition = "TEXT")
    private String parametrosFiltro;

    @Column(name = "fecha_generacion", nullable = false)
    private LocalDateTime fechaGeneracion;

    // Periodo que cubre el reporte (solo los de eventos). Null = todos los eventos, sin filtro de fechas.
    @Column(name = "fecha_desde")
    private LocalDate fechaDesde;

    @Column(name = "fecha_hasta")
    private LocalDate fechaHasta;

    @Column(name = "datos_resumen", columnDefinition = "LONGTEXT")
    private String datosResumen; 
}