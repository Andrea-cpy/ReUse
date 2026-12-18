package pe.edu.pucp.reuse.reportes;

import java.util.Map;
import java.util.StringJoiner;
import java.util.TreeMap;

/**
 * F-05: subtotales de los reportes que se arman mientras Jasper recorre las filas. El .jrxml guarda
 * el mapa en una variable (calculation="Nothing") que se actualiza con contar(...) en cada fila y lo
 * imprime en el resumen con texto(...).
 */
public final class ResumenReporte {
    private ResumenReporte() {
    }

    /** Mapa vacio para el initialValueExpression de la variable. */
    public static Map<String, int[]> nuevo() {
        return new TreeMap<>();
    }

    /**
     * Suma la fila al motivo: posicion 0 = total, 1 = pendientes, 2 = sancionados, 3 = desestimados.
     * Devuelve el mismo mapa para usarlo como valor de la variable.
     */
    public static Map<String, int[]> contar(Map<String, int[]> mapa, String motivo, String estadoRevision) {
        int[] cuenta = mapa.computeIfAbsent(motivo == null ? "Sin motivo" : motivo, m -> new int[4]);
        cuenta[0]++;
        if ("PENDIENTE".equals(estadoRevision)) {
            cuenta[1]++;
        } else if ("SANCIONADO".equals(estadoRevision)) {
            cuenta[2]++;
        } else if ("DESESTIMADO".equals(estadoRevision)) {
            cuenta[3]++;
        }
        return mapa;
    }

    /** "No se presentó a la cita: 3 (1 pendiente, 2 sancionadas, 0 desestimadas) · Spam: 1 (…)". */
    public static String texto(Map<String, int[]> mapa) {
        if (mapa == null || mapa.isEmpty()) {
            return "Sin denuncias.";
        }
        StringJoiner partes = new StringJoiner(" · ");
        for (Map.Entry<String, int[]> e : mapa.entrySet()) {
            int[] c = e.getValue();
            partes.add(e.getKey() + ": " + c[0] + " (" + c[1] + (c[1] == 1 ? " pendiente, " : " pendientes, ")
                    + c[2] + (c[2] == 1 ? " sancionada, " : " sancionadas, ")
                    + c[3] + (c[3] == 1 ? " desestimada)" : " desestimadas)"));
        }
        return partes.toString();
    }
}
