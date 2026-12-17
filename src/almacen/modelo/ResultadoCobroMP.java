package almacen.modelo;

/**
 * Representa el resultado de una operación o consulta de estado (Polling)
 * contra la API REST de Mercado Pago (Instore Orders / Merchant Orders).
 */
public class ResultadoCobroMP {

    public static final String ESTADO_PENDIENTE = "PENDIENTE";
    public static final String ESTADO_EN_PROCESO = "EN_PROCESO";
    public static final String ESTADO_APROBADO = "APROBADO";
    public static final String ESTADO_RECHAZADO = "RECHAZADO";
    public static final String ESTADO_ERROR = "ERROR";

    private final String estado;
    private final String externalReference;
    private final String idOrdenMP;
    private final String idPagoMP;
    private final double montoPagado;
    private final String mensajeDetalle;

    public ResultadoCobroMP(String estado, String externalReference, String idOrdenMP,
                            String idPagoMP, double montoPagado, String mensajeDetalle) {
        this.estado = estado != null ? estado : ESTADO_PENDIENTE;
        this.externalReference = externalReference != null ? externalReference : "";
        this.idOrdenMP = idOrdenMP != null ? idOrdenMP : "";
        this.idPagoMP = idPagoMP != null ? idPagoMP : "";
        this.montoPagado = montoPagado;
        this.mensajeDetalle = mensajeDetalle != null ? mensajeDetalle : "";
    }

    public static ResultadoCobroMP pendiente(String externalReference, String mensaje) {
        return new ResultadoCobroMP(ESTADO_PENDIENTE, externalReference, "", "", 0.0, mensaje);
    }

    public static ResultadoCobroMP enProceso(String externalReference, String idOrden, String mensaje) {
        return new ResultadoCobroMP(ESTADO_EN_PROCESO, externalReference, idOrden, "", 0.0, mensaje);
    }

    public static ResultadoCobroMP aprobado(String externalReference, String idOrden, String idPago,
                                            double montoPagado, String mensaje) {
        return new ResultadoCobroMP(ESTADO_APROBADO, externalReference, idOrden, idPago, montoPagado, mensaje);
    }

    public static ResultadoCobroMP rechazado(String externalReference, String idOrden, String mensaje) {
        return new ResultadoCobroMP(ESTADO_RECHAZADO, externalReference, idOrden, "", 0.0, mensaje);
    }

    public static ResultadoCobroMP error(String externalReference, String mensajeError) {
        return new ResultadoCobroMP(ESTADO_ERROR, externalReference, "", "", 0.0, mensajeError);
    }

    public boolean isAprobado() {
        return ESTADO_APROBADO.equalsIgnoreCase(this.estado);
    }

    public boolean isError() {
        return ESTADO_ERROR.equalsIgnoreCase(this.estado);
    }

    public String getEstado() {
        return estado;
    }

    public String getExternalReference() {
        return externalReference;
    }

    public String getIdOrdenMP() {
        return idOrdenMP;
    }

    public String getIdPagoMP() {
        return idPagoMP;
    }

    public double getMontoPagado() {
        return montoPagado;
    }

    public String getMensajeDetalle() {
        return mensajeDetalle;
    }
}
