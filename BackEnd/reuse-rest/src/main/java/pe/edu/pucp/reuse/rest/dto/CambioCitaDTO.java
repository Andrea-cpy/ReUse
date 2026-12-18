package pe.edu.pucp.reuse.rest.dto;

/**
 * L12-02: datos para reprogramar (punto, fecha y hora; motivo opcional) o cancelar una cita
 * (solo motivo, obligatorio).
 */
public class CambioCitaDTO {
    private int idPuntoEntrega;
    private String fechaHora;
    private String motivo;

    public CambioCitaDTO() {
    }

    public int getIdPuntoEntrega() {
        return idPuntoEntrega;
    }

    public void setIdPuntoEntrega(int idPuntoEntrega) {
        this.idPuntoEntrega = idPuntoEntrega;
    }

    public String getFechaHora() {
        return fechaHora;
    }

    public void setFechaHora(String fechaHora) {
        this.fechaHora = fechaHora;
    }

    public String getMotivo() {
        return motivo;
    }

    public void setMotivo(String motivo) {
        this.motivo = motivo;
    }
}
