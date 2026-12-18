package pe.edu.pucp.reuse.bl;

/**
 * Error de negocio: una regla no se cumple o la operacion no pudo completarse.
 * Es lo unico que ve el programa principal; los SQLException del DAO se
 * convierten en BLException con un mensaje claro.
 */
public class BLException extends Exception {

    /** L12-04: codigo para que el cliente distinga el caso, sin mostrarlo al usuario. */
    public static final String CUENTA_SUSPENDIDA = "CUENTA_SUSPENDIDA";

    private String codigo;

    public BLException(String mensaje) {
        super(mensaje);
    }

    /** L12-04: error de negocio con un codigo (por ejemplo CUENTA_SUSPENDIDA). */
    public static BLException conCodigo(String mensaje, String codigo) {
        BLException ex = new BLException(mensaje);
        ex.codigo = codigo;
        return ex;
    }

    public String getCodigo() {
        return codigo;
    }

    public BLException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
