package pe.edu.pucp.reuse.bl;

import pe.edu.pucp.reuse.modelo.mensajeria.CanalChat;
import pe.edu.pucp.reuse.modelo.moderacion.ReporteUsuario;

public interface ReporteUsuarioBL extends RegistroBL<ReporteUsuario> {

    /**
     * Sanciona el reporte y, si el denunciado acumula 4 o mas sanciones en
     * 90 dias, suspende su cuenta en la misma transaccion. Devuelve true si
     * la cuenta fue suspendida.
     */
    boolean sancionar(int idReporte, int idAdministrador) throws BLException;

    void desestimar(int idReporte, int idAdministrador) throws BLException;

    /** RF-13: sanciones recibidas por el usuario en la ventana de dias de la regla de suspension. */
    int contarSancionesRecientes(int idUsuario) throws BLException;

    /**
     * C06: chat del anuncio y comprador de la transaccion del reporte (sin importar quien reporto);
     * null si el reporte no tiene transaccion o si no hay chat.
     */
    CanalChat buscarChat(int idReporte) throws BLException;
}
