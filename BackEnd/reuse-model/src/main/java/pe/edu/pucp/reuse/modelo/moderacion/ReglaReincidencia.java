package pe.edu.pucp.reuse.modelo.moderacion;

/**
 * RF-13 (catalogo de requisitos v6.0): una cuenta se suspende automaticamente al acumular
 * SANCIONES_PARA_SUSPENDER o mas sanciones por reportes de usuario en los ultimos DIAS_VENTANA dias.
 * L12-07: es el unico lugar con estos valores. Los usan la capa de negocio (ReporteUsuarioBLImpl),
 * la API (/usuarios/{id}/reputacion) y el reporte PDF de usuarios (reuse-reportes).
 */
public final class ReglaReincidencia {
    public static final int SANCIONES_PARA_SUSPENDER = 4;
    public static final int DIAS_VENTANA = 90;

    private ReglaReincidencia() {
    }
}
