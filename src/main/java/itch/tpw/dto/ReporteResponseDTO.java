package itch.tpw.dto;

import java.time.LocalDateTime;

import com.fasterxml.jackson.databind.JsonNode;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ReporteResponseDTO {
    private Long id;
    private String tipoReporte;
    private String parametrosFiltro;
    private LocalDateTime fechaGeneracion;
    private JsonNode datosResumen;
}