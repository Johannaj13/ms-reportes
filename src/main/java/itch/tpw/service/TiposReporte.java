package itch.tpw.service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Catalogo de reportes que sabe generar ms-reportes.
 * El front muestra estos mismos tipos en su selector (GET /api/v1/reportes/tipos).
 *  - origen EVENTOS: se arma con GET /api/v1/eventos de ms-eventos y acepta periodo (fechaDesde / fechaHasta).
 *  - origen USUARIOS: se arma con GET /api/v1/usuarios de ms-usuarios; es el padron actual, sin periodo
 *    (ms-usuarios no manda fecha de registro).
 */
public final class TiposReporte {

    public record Tipo(String clave, String origen, String nombre, String tituloPdf, boolean usaPeriodo) {}

    public static final Map<String, Tipo> TODOS = new LinkedHashMap<>();

    static {
        agregar("EVENTOS", "EVENTOS", "Eventos por estado", "EVENTOS POR ESTADO", true);
        agregar("EVENTOS_CATEGORIA", "EVENTOS", "Eventos por categoría", "EVENTOS POR CATEGORÍA", true);
        agregar("EVENTOS_ORGANIZADOR", "EVENTOS", "Eventos por organizador", "EVENTOS POR ORGANIZADOR", true);
        agregar("EVENTOS_MODALIDAD", "EVENTOS", "Eventos al aire libre y techados", "EVENTOS POR MODALIDAD", true);
        agregar("EVENTOS_CUPO", "EVENTOS", "Cupo ofrecido por categoría", "CUPO OFRECIDO POR CATEGORÍA", true);
        agregar("USUARIOS", "USUARIOS", "Usuarios por rol", "USUARIOS POR ROL", false);
        agregar("USUARIOS_ESTADO", "USUARIOS", "Usuarios activos e inactivos", "USUARIOS POR ESTADO", false);
    }

    private static void agregar(String clave, String origen, String nombre, String tituloPdf, boolean usaPeriodo) {
        TODOS.put(clave, new Tipo(clave, origen, nombre, tituloPdf, usaPeriodo));
    }

    /** Titulo para el encabezado del PDF; si el tipo ya no existe se usa la clave tal cual. */
    public static String tituloPdf(String clave) {
        Tipo t = clave != null ? TODOS.get(clave) : null;
        return t != null ? t.tituloPdf() : clave;
    }

    private TiposReporte() {}
}
