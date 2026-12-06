package itch.tpw.service;

import java.io.ByteArrayOutputStream;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.stream.StreamSupport;

import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import com.fasterxml.jackson.databind.JsonNode;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;

import itch.tpw.entity.Reporte;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ReportePdfService {

    private final GraficoService graficoService;
    private final TemplateEngine templateEngine; 

    /** Genera el PDF en memoria: no se guarda en disco (en la nube el disco se borra al reiniciar). */
    public byte[] generarPdfReporte(Reporte reporte, JsonNode datos) throws Exception {
        // 1. Preparar el contexto de variables para Thymeleaf
        Context context = new Context();
        context.setVariable("tipoReporte", TiposReporte.tituloPdf(reporte.getTipoReporte()));
        context.setVariable("idReporte", reporte.getId());
        
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
        context.setVariable("fechaEmision", reporte.getFechaGeneracion() != null ? reporte.getFechaGeneracion().format(fmt) : "N/A");
        
        String alcance = (reporte.getParametrosFiltro() != null && !reporte.getParametrosFiltro().isBlank())
                ? reporte.getParametrosFiltro() : "Sin filtros específicos (Global)";
        context.setVariable("alcance", alcance);

        String descripcion = (datos != null && datos.has("descripcionEjecutiva"))
                ? datos.get("descripcionEjecutiva").asText()
                : "Este documento presenta el consolidado estadístico extraído en tiempo real del sistema.";
        context.setVariable("descripcionEjecutiva", descripcion);

        // 2. Extraer datos para la Tabla y Gráfica
        List<FilaReporte> filasTabla = new ArrayList<>();
        long totalGeneral = 0;
        String base64Image = null;

        if (datos != null && datos.has("labels") && datos.has("values")) {
            List<String> labels = toList(datos.get("labels"));
            List<Long> values = toLongList(datos.get("values"));
            
            totalGeneral = values.stream().mapToLong(Long::longValue).sum();

            for (int i = 0; i < labels.size(); i++) {
                long cant = values.get(i);
                double pct = totalGeneral > 0 ? (cant * 100.0) / totalGeneral : 0.0;
                String pctFormatted = String.format("%.1f", pct).replace(",", "."); // Evitar problemas de coma
                filasTabla.add(new FilaReporte(labels.get(i), cant, pctFormatted));
            }

            // Generar Gráfica y convertir a Base64
            String chartType = datos.path("chartType").asText("bar");
            String tituloGrafica = datos.path("titulo").asText("Distribución Estadística");
            byte[] pngChart = "pie".equalsIgnoreCase(chartType)
                    ? graficoService.generarPieChart(tituloGrafica, labels, values)
                    : graficoService.generarBarChart(tituloGrafica, "Categoría", "Total", labels, values);
            
            base64Image = Base64.getEncoder().encodeToString(pngChart);
        }

        context.setVariable("filasTabla", filasTabla);
        context.setVariable("totalGeneral", totalGeneral);
        context.setVariable("imagenGraficaBase64", base64Image);

        // 3. Procesar plantilla HTML con Thymeleaf
        String htmlProcesado = templateEngine.process("reporte", context);

        // 4. Convertir HTML a PDF usando OpenHTMLtoPDF
        try (ByteArrayOutputStream os = new ByteArrayOutputStream()) {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFastMode();
            builder.withHtmlContent(htmlProcesado, "file:///"); // Base URI para recursos locales
            builder.toStream(os);
            builder.run();
            return os.toByteArray();
        }
    }

    // Métodos de ayuda
    private List<String> toList(JsonNode array) {
        return StreamSupport.stream(array.spliterator(), false).map(JsonNode::asText).toList();
    }

    private List<Long> toLongList(JsonNode array) {
        return StreamSupport.stream(array.spliterator(), false).map(JsonNode::asLong).toList();
    }

    // Clase auxiliar (DTO) para enviar las filas estructuradas a la vista HTML
    @Data
    @AllArgsConstructor
    public static class FilaReporte {
        private String categoria;
        private Long cantidad;
        private String porcentaje;
    }
}