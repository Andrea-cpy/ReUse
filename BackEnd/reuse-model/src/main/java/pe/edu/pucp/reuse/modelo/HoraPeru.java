package pe.edu.pucp.reuse.modelo;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * P-01: hora de negocio de ReUse. Todas las fechas se guardan, se comparan y se muestran en hora de Peru
 * (America/Lima, UTC-5, sin horario de verano), sin depender de la zona horaria del servidor (RDS y las
 * instancias de AWS estan en UTC). Usar HoraPeru.ahora() / hoy() en lugar de LocalDateTime.now() / LocalDate.now().
 */
public final class HoraPeru {
    public static final ZoneId ZONA_PERU = ZoneId.of("America/Lima");
    /** Desplazamiento fijo para la sesion de MySQL (SET time_zone). Peru no tiene horario de verano. */
    public static final String DESPLAZAMIENTO_MYSQL = "-05:00";

    private HoraPeru() {
    }

    public static LocalDateTime ahora() {
        return LocalDateTime.now(ZONA_PERU);
    }

    public static LocalDate hoy() {
        return LocalDate.now(ZONA_PERU);
    }
}
