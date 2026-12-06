package itch.tpw.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.ToLongFunction;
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
    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final long MAX_DIAS_PERIODO = 366 * 5; // evita rangos absurdos (5 años)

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
     * Genera y guarda un reporte. Cuerpo: { tipoReporte, fechaDesde?, fechaHasta?, parametrosFiltro? }.
     *  - tipoReporte: una clave de {@link TiposReporte} (GET /api/v1/reportes/tipos).
     *  - fechaDesde / fechaHasta ("2026-12-01"): solo para reportes de eventos. Van juntas o ninguna.
     *    Cuenta los eventos cuyo dia (o alguno de sus dias) cae dentro del periodo.
     *  - parametrosFiltro: texto corto que describe el periodo ("Mes: diciembre de 2026"); se muestra en el PDF.
     * Si el tipo o las fechas no son validos (400) o el micro de origen no responde (502), NO se guarda nada.
     */
    public Reporte generarReporte(Reporte reporte, String token) {
        if (reporte == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Falta el cuerpo de la peticion.");
        }
        reporte.setId(null); // evita que el cliente sobrescriba un reporte existente mandando su id

        String clave = reporte.getTipoReporte() != null
                ? reporte.getTipoReporte().trim().toUpperCase()
                : "";
        TiposReporte.Tipo tipo = TiposReporte.TODOS.get(clave);
        if (tipo == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Tipo de reporte no soportado: '" + clave + "'. Usa uno de: " + String.join(", ", TiposReporte.TODOS.keySet()) + ".");
        }
        reporte.setTipoReporte(clave);
        validarPeriodo(reporte, tipo);
        reporte.setParametrosFiltro(describirFiltro(reporte, tipo));
        reporte.setFechaGeneracion(LocalDateTime.now(ZONA));

        try {
            reporte.setDatosResumen("EVENTOS".equals(tipo.origen())
                    ? generarResumenEventos(tipo, reporte.getFechaDesde(), reporte.getFechaHasta(), token)
                    : generarResumenUsuarios(tipo, token));
        } catch (Exception e) {
            String origen = "USUARIOS".equals(tipo.origen()) ? "ms-usuarios" : "ms-eventos";
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "No se pudo generar el reporte: " + origen + " no respondio (" + e.getMessage() + ")");
        }

        return reporteRepository.save(reporte);
    }

    // ---------- Periodo ----------

    private void validarPeriodo(Reporte r, TiposReporte.Tipo tipo) {
        LocalDate desde = r.getFechaDesde();
        LocalDate hasta = r.getFechaHasta();
        if (!tipo.usaPeriodo()) { // el padron de usuarios no depende de fechas
            r.setFechaDesde(null);
            r.setFechaHasta(null);
            return;
        }
        if (desde == null && hasta == null) return; // sin periodo = todos los eventos
        if (desde == null || hasta == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Manda fechaDesde y fechaHasta juntas (o ninguna).");
        }
        if (hasta.isBefore(desde)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La fecha final no puede ser antes de la inicial.");
        }
        if (ChronoUnit.DAYS.between(desde, hasta) > MAX_DIAS_PERIODO) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El periodo no puede pasar de 5 años.");
        }
    }

    /** Texto del "Alcance" del PDF: la descripcion del front (si llega) mas el rango exacto. */
    private String describirFiltro(Reporte r, TiposReporte.Tipo tipo) {
        if (!tipo.usaPeriodo()) return "Padrón actual de usuarios (no depende de fechas)";
        if (r.getFechaDesde() == null) return "Todos los eventos registrados (sin filtro de fechas)";
        String rango = "del " + r.getFechaDesde().format(DMY) + " al " + r.getFechaHasta().format(DMY);
        String etiqueta = r.getParametrosFiltro() != null ? r.getParametrosFiltro().trim() : "";
        if (etiqueta.length() > 80) etiqueta = etiqueta.substring(0, 80);
        return etiqueta.isEmpty() ? "Eventos " + rango : etiqueta + " (" + rango + ")";
    }

    private static LocalDate leerFecha(String texto) {
        if (texto == null || texto.length() < 10) return null;
        try {
            return LocalDate.parse(texto.substring(0, 10));
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** El evento ocupa [fecha, fechaFin]: entra si ese rango toca el periodo. Sin fecha (sin reserva) no entra. */
    private static boolean dentroDelPeriodo(EventoClient.EventoResponse e, LocalDate desde, LocalDate hasta) {
        if (desde == null) return true;
        LocalDate inicio = leerFecha(e.getFecha());
        if (inicio == null) return false;
        LocalDate fin = leerFecha(e.getFechaFin());
        if (fin == null || fin.isBefore(inicio)) fin = inicio;
        return !inicio.isAfter(hasta) && !fin.isBefore(desde);
    }

    // ---------- Eventos ----------

    private String generarResumenEventos(TiposReporte.Tipo tipo, LocalDate desde, LocalDate hasta, String token) throws Exception {
        List<EventoClient.EventoResponse> eventos = eventoClient.obtenerTodosLosEventos(token).stream()
                .filter(e -> dentroDelPeriodo(e, desde, hasta))
                .collect(Collectors.toList());

        String periodo = desde == null ? "en todo el historial"
                : "entre el " + desde.format(DMY) + " y el " + hasta.format(DMY);
        long alAireLibre = eventos.stream().filter(e -> Boolean.TRUE.equals(e.getEsAlAireLibre())).count();

        Map<String, Long> conteo;
        String chartType = "bar";
        String titulo;
        String analisis;
        long total = eventos.size();

        switch (tipo.clave()) {
            case "EVENTOS_CATEGORIA" -> {
                conteo = contar(eventos, e -> texto(e.getCategoriaNombre(), "Sin categoría"), e -> 1);
                titulo = "Eventos por Categoría";
                analisis = String.format("Se registran %d eventos %s, distribuidos en %d categorías. "
                        + "La tabla muestra cuántas actividades corresponden a cada categoría.", total, periodo, conteo.size());
            }
            case "EVENTOS_ORGANIZADOR" -> {
                conteo = contar(eventos, e -> texto(e.getOrganizadorNombre(), "Organizador no disponible"), e -> 1);
                titulo = "Eventos por Organizador";
                analisis = String.format("Se registran %d eventos %s, a cargo de %d organizadores. "
                        + "La tabla muestra cuántas actividades tiene cada responsable.", total, periodo, conteo.size());
            }
            case "EVENTOS_MODALIDAD" -> {
                conteo = new LinkedHashMap<>();
                conteo.put("Al aire libre", alAireLibre);
                conteo.put("Techado", total - alAireLibre);
                chartType = "pie";
                titulo = "Eventos al Aire Libre y Techados";
                analisis = String.format("Se registran %d eventos %s: %d en espacios al aire libre (sensibles al clima) y %d en recintos techados.",
                        total, periodo, alAireLibre, total - alAireLibre);
            }
            case "EVENTOS_CUPO" -> {
                conteo = contar(eventos, e -> texto(e.getCategoriaNombre(), "Sin categoría"),
                        e -> e.getCupoMaximo() != null ? e.getCupoMaximo() : 0);
                total = conteo.values().stream().mapToLong(Long::longValue).sum();
                titulo = "Cupo Ofrecido por Categoría";
                analisis = String.format("Los %d eventos %s ofrecen en conjunto %d lugares. "
                        + "La tabla suma el cupo máximo de los eventos de cada categoría.", eventos.size(), periodo, total);
            }
            default -> { // EVENTOS
                conteo = contar(eventos, e -> texto(e.getEstado(), null), e -> 1);
                titulo = "Estado Operativo de Eventos Institucionales";
                analisis = String.format(
                        "Este informe presenta el balance operativo de las actividades registradas en el Instituto Tecnológico de Chilpancingo. "
                        + "Se registran un total de %d eventos institucionales %s (%d programados en espacios al aire libre y %d en recintos techados). "
                        + "A continuación se muestra el desglose cuantitativo según el estatus actual de cada actividad.",
                        total, periodo, alAireLibre, total - alAireLibre);
            }
        }
        return armarResumen(tipo.clave(), chartType, titulo, analisis, total, conteo);
    }

    // ---------- Usuarios ----------

    private String generarResumenUsuarios(TiposReporte.Tipo tipo, String token) throws Exception {
        List<UsuarioClient.UsuarioResponse> usuarios = usuarioClient.obtenerTodosLosUsuarios(token);
        long activos = usuarios.stream().filter(u -> "ACTIVO".equalsIgnoreCase(u.getEstado())).count();

        if ("USUARIOS_ESTADO".equals(tipo.clave())) {
            Map<String, Long> conteo = new LinkedHashMap<>();
            conteo.put("Activos", activos);
            conteo.put("Inactivos", usuarios.size() - activos);
            String analisis = String.format("De las %d cuentas registradas en EventoITCH, %d están activas y %d inactivas.",
                    usuarios.size(), activos, usuarios.size() - activos);
            return armarResumen(tipo.clave(), "pie", "Usuarios Activos e Inactivos", analisis, usuarios.size(), conteo);
        }

        Map<String, Long> conteo = contar(usuarios, u -> texto(u.getTipoUsuario(), null), u -> 1);
        String analisis = String.format(
                "El presente informe consolida el padrón de cuentas registradas en la plataforma EventoITCH. "
                + "Actualmente se contabilizan %d usuarios totales en el sistema, de los cuales %d se encuentran en estado activo. "
                + "La distribución porcentual por perfil institucional (Estudiantes, Docentes, Administradores e Invitados) se detalla en la tabla y gráfica adjuntas.",
                usuarios.size(), activos);
        return armarResumen(tipo.clave(), "pie", "Distribución de Usuarios Registrados por Rol", analisis, usuarios.size(), conteo);
    }

    // ---------- Ayudas ----------

    private static String texto(String valor, String siVacio) {
        return valor != null && !valor.isBlank() ? valor.trim() : siVacio;
    }

    /** Agrupa por la clave (las null se ignoran), suma el valor y ordena de mayor a menor. */
    private static <T> Map<String, Long> contar(List<T> lista, Function<T, String> clave, ToLongFunction<T> valor) {
        Map<String, Long> suma = new LinkedHashMap<>();
        for (T x : lista) {
            String k = clave.apply(x);
            if (k != null) suma.merge(k, valor.applyAsLong(x), Long::sum);
        }
        return suma.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a, LinkedHashMap::new));
    }

    private String armarResumen(String tipo, String chartType, String titulo, String analisis, long total, Map<String, Long> conteo) throws Exception {
        Map<String, Object> resumen = new LinkedHashMap<>();
        resumen.put("tipo", tipo);
        resumen.put("chartType", chartType);
        resumen.put("titulo", titulo);
        resumen.put("descripcionEjecutiva", analisis);
        resumen.put("totalGeneral", total);
        resumen.put("labels", new ArrayList<>(conteo.keySet()));
        resumen.put("values", new ArrayList<>(conteo.values()));
        return objectMapper.writeValueAsString(resumen);
    }

    // ---------- Consultas ----------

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
