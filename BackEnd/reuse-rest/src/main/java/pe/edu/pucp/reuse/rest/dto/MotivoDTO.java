package pe.edu.pucp.reuse.rest.dto;

/** L12-04: motivo de una accion de moderacion (por ejemplo, suspender una cuenta). */
public class MotivoDTO {
    private String motivo;

    public MotivoDTO() {
    }

    public String getMotivo() {
        return motivo;
    }

    public void setMotivo(String motivo) {
        this.motivo = motivo;
    }
}
