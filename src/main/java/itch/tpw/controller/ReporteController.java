
package itch.tpw.controller;

import java.util.Collection;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import itch.tpw.entity.Reporte;
import itch.tpw.service.ReporteService;
import itch.tpw.service.TiposReporte;

@RestController
@RequestMapping("/api/v1/reportes")
public class ReporteController {

    private final ReporteService reporteService;

    public ReporteController(ReporteService reporteService) {
        this.reporteService = reporteService;
    }

    @PostMapping
    public ResponseEntity<Reporte> crearReporte(
            @RequestHeader(value = "Authorization", required = false) String token,
            @RequestBody Reporte reporte) {
        Reporte nuevoReporte = reporteService.generarReporte(reporte, token);
        return ResponseEntity.status(HttpStatus.CREATED).body(nuevoReporte);
    }

    @GetMapping
    public ResponseEntity<List<Reporte>> listarReportes() {
        return ResponseEntity.ok(reporteService.listarTodos());
    }

    /** Catalogo de tipos de reporte (clave, nombre, si acepta periodo) para el selector del front. */
    @GetMapping("/tipos")
    public ResponseEntity<Collection<TiposReporte.Tipo>> listarTipos() {
        return ResponseEntity.ok(TiposReporte.TODOS.values());
    }

    @GetMapping("/{id}")
    public ResponseEntity<Reporte> obtenerReportePorId(@PathVariable Long id) {
        return ResponseEntity.ok(reporteService.obtenerReportePorId(id));
    }

    @GetMapping("/tipo/{tipoReporte}")
    public ResponseEntity<List<Reporte>> listarPorTipo(@PathVariable String tipoReporte) {
        return ResponseEntity.ok(reporteService.buscarPorTipo(tipoReporte));
    }
    
    @GetMapping("/{id}/pdf")
    public ResponseEntity<byte[]> descargarPdf(@PathVariable Long id) throws Exception {
        byte[] contenido = reporteService.generarPdfDeReporte(id);

        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=\"reporte-" + id + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(contenido);
    }
}
