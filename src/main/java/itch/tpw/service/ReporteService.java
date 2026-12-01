package itch.tpw.service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Set;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import itch.tpw.client.EventoClient;
import itch.tpw.client.UsuarioClient;
import itch.tpw.dto.ReporteResponseDTO;
import itch.tpw.entity.Reporte;
import itch.tpw.repository.ReporteRepository;

@Service
public class ReporteService {

    private static final ZoneId ZONA = ZoneId.of("America/Mexico_City");
    private static final Set<String> TIPOS_VALIDOS = Set.of("USUARIOS", "EVENTOS");

    private final ReporteRepository reporteRepository;
    private final UsuarioClient usuarioClient;
    private final EventoClient eventoClient;
    private final ReportePdfService reportePdfService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ReporteService(
            ReporteRepository reporteRepository,
            UsuarioClient usuarioClient,
            EventoClient eventoClient,
            ReportePdfService reportePdfService) {
        this.reporteRepository = reporteRepository;
        this.usuarioClient = usuarioClient;
        this.eventoClient = eventoClient;
        this.reportePdfService = reportePdfService;
    }

    /**
     * Genera y guarda un reporte. Si el tipo no es valido (400) o el micro de origen
     * no responde (502), NO se guarda nada: antes se guardaba un "reporte" con el error adentro.
     */
    public Reporte generarReporte(Reporte reporte, String token) {
        if (reporte == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Falta el cuerpo de la peticion.");
        }
        reporte.setId(null); // evita que el cliente sobrescriba un reporte existente mandando su id

        String tipo = reporte.getTipoReporte() != null
                ? reporte.getTipoReporte().trim().toUpperCase()
                : "";
        if (!TIPOS_VALIDOS.contains(tipo)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Tipo de reporte no soportado: '" + tipo + "'. Usa 'USUARIOS' o 'EVENTOS'.");
        }
        reporte.setTipoReporte(tipo);
        reporte.setFechaGeneracion(LocalDateTime.now(ZONA));

        try {
            reporte.setDatosResumen("USUARIOS".equals(tipo)
                    ? generarResumenUsuarios(token)
                    : generarResumenEventos(token));
        } catch (Exception e) {
            String origen = "USUARIOS".equals(tipo) ? "ms-usuarios" : "ms-eventos";
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "No se pudo generar el reporte: " + origen + " no respondio (" + e.getMessage() + ")");
        }

        return reporteRepository.save(reporte);
    }

    private String generarResumenUsuarios(String token) throws Exception {
        List<UsuarioClient.UsuarioResponse> usuarios = usuarioClient.obtenerTodosLosUsuarios(token);

        Map<String, Long> usuariosPorRol = usuarios.stream()
                .filter(u -> u.getTipoUsuario() != null && !u.getTipoUsuario().isBlank())
                .collect(Collectors.groupingBy(UsuarioClient.UsuarioResponse::getTipoUsuario, Collectors.counting()));

        List<String> labels = new ArrayList<>(usuariosPorRol.keySet());
        labels.sort(String::compareTo);
        List<Long> values = labels.stream().map(usuariosPorRol::get).collect(Collectors.toList());

        long activos = usuarios.stream()
                .filter(u -> "ACTIVO".equalsIgnoreCase(u.getEstado()))
                .count();

        String textoAnalisis = String.format(
                "El presente informe consolida el padrón de cuentas registradas en la plataforma EventoITCH. "
                + "Actualmente se contabilizan %d usuarios totales en el sistema, de los cuales %d se encuentran en estado activo. "
                + "La distribución porcentual por perfil institucional (Estudiantes, Docentes, Administradores e Invitados) se detalla en la tabla y gráfica adjuntas.",
                usuarios.size(), activos);

        Map<String, Object> resumen = new LinkedHashMap<>();
        resumen.put("tipo", "USUARIOS");
        resumen.put("chartType", "pie");
        resumen.put("titulo", "Distribución de Usuarios Registrados por Rol");
        resumen.put("descripcionEjecutiva", textoAnalisis);
        resumen.put("totalGeneral", usuarios.size());
        resumen.put("labels", labels);
        resumen.put("values", values);

        return objectMapper.writeValueAsString(resumen);
    }

    private String generarResumenEventos(String token) throws Exception {
        List<EventoClient.EventoResponse> eventos = eventoClient.obtenerTodosLosEventos(token);

        Map<String, Long> eventosPorEstado = eventos.stream()
                .filter(e -> e.getEstado() != null && !e.getEstado().isBlank())
                .collect(Collectors.groupingBy(EventoClient.EventoResponse::getEstado, Collectors.counting()));

        List<String> labels = new ArrayList<>(eventosPorEstado.keySet());
        labels.sort(String::compareTo);
        List<Long> values = labels.stream().map(eventosPorEstado::get).collect(Collectors.toList());

        long alAireLibre = eventos.stream().filter(e -> Boolean.TRUE.equals(e.getEsAlAireLibre())).count();

        String textoAnalisis = String.format(
                "Este informe presenta el balance operativo de las actividades registradas en el Instituto Tecnológico de Chilpancingo. "
                + "Se registran un total de %d eventos institucionales (%d programados en espacios al aire libre y %d en recintos techados). "
                + "A continuación se muestra el desglose cuantitativo según el estatus actual de cada actividad.",
                eventos.size(), alAireLibre, (eventos.size() - alAireLibre));

        Map<String, Object> resumen = new LinkedHashMap<>();
        resumen.put("tipo", "EVENTOS");
        resumen.put("chartType", "bar");
        resumen.put("titulo", "Estado Operativo de Eventos Institucionales");
        resumen.put("descripcionEjecutiva", textoAnalisis);
        resumen.put("totalGeneral", eventos.size());
        resumen.put("labels", labels);
        resumen.put("values", values);

        return objectMapper.writeValueAsString(resumen);
    }

    public List<Reporte> listarTodos() { 
        return reporteRepository.findAll(); 
    }

    public List<Reporte> buscarPorTipo(String tipo) { 
        return reporteRepository.findByTipoReporte(tipo != null ? tipo.trim().toUpperCase() : null); 
    }

    public Reporte obtenerReportePorId(Long id) {
        return reporteRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Reporte no encontrado con id: " + id));
    }

    public byte[] generarPdfDeReporte(Long id) throws Exception {
        Reporte reporte = obtenerReportePorId(id);
        JsonNode datos = reporte.getDatosResumen() != null 
                ? objectMapper.readTree(reporte.getDatosResumen()) 
                : null;
        return reportePdfService.generarPdfReporte(reporte, datos);
    }

    public ReporteResponseDTO toDTO(Reporte reporte) {
        JsonNode datos = null;
        try {
            if (reporte.getDatosResumen() != null) {
                datos = objectMapper.readTree(reporte.getDatosResumen());
            }
        } catch (Exception ignored) {}

        return ReporteResponseDTO.builder()
                .id(reporte.getId())
                .tipoReporte(reporte.getTipoReporte())
                .parametrosFiltro(reporte.getParametrosFiltro())
                .fechaGeneracion(reporte.getFechaGeneracion())
                .datosResumen(datos)
                .build();
    }
}