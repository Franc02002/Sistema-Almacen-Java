package almacen.modelo;

import almacen.util.MonedaUtil;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

/**
 * Representa una transacción de Venta en el almacén con precisión financiera
 * exacta ({@link BigDecimal}).
 */
public class Venta {

    public static final String ESTADO_PAGADA = "PAGADA";
    public static final String ESTADO_PENDIENTE_PAGO = "PENDIENTE_PAGO";
    public static final String ESTADO_ANULADA = "ANULADA";

    private int idVenta;
    private Timestamp fechaHora;
    private BigDecimal montoTotal;
    private int cantidadItems;
    private String metodoPago;
    private String estadoPago;
    private Integer idCliente;
    private String nombreCliente;
    private BigDecimal saldoPendiente;
    private String referenciaExternaMP;
    private BigDecimal montoRecibido;
    private BigDecimal vuelto;
    private Integer idUsuario;
    private String usuarioNombre;
    private Integer idTurno;
    private String motivoAnulacion;
    private Timestamp fechaAnulacion;
    private String usuarioAnulacion;
    private List<DetalleVenta> detalles;
    private List<PagoVenta> pagos;

    public Venta() {
        this.idVenta = 0;
        this.fechaHora = new Timestamp(System.currentTimeMillis());
        this.montoTotal = MonedaUtil.CERO_MONEDA;
        this.cantidadItems = 0;
        this.metodoPago = "EFECTIVO";
        this.estadoPago = ESTADO_PAGADA;
        this.idCliente = null;
        this.nombreCliente = "";
        this.saldoPendiente = MonedaUtil.CERO_MONEDA;
        this.referenciaExternaMP = "";
        this.montoRecibido = MonedaUtil.CERO_MONEDA;
        this.vuelto = MonedaUtil.CERO_MONEDA;
        this.idUsuario = null;
        this.usuarioNombre = "";
        this.idTurno = null;
        this.motivoAnulacion = "";
        this.fechaAnulacion = null;
        this.usuarioAnulacion = "";
        this.detalles = new ArrayList<>();
        this.pagos = new ArrayList<>();
    }

    /**
     * Recorre todos los renglones de la venta sumando subtotales con
     * {@link BigDecimal}.
     */
    public void recalcularTotales() {
        BigDecimal sumaMonto = MonedaUtil.CERO_MONEDA;
        int sumaUnidades = 0;

        for (int i = 0; i < this.detalles.size(); i++) {
            DetalleVenta item = this.detalles.get(i);
            item.recalcularSubtotal();
            sumaMonto = sumaMonto.add(item.getSubtotalDecimal());
            sumaUnidades = sumaUnidades + item.getCantidad();
        }

        this.montoTotal = MonedaUtil.redondearMoneda(sumaMonto);
        this.cantidadItems = sumaUnidades;
    }

    public int getIdVenta() {
        return idVenta;
    }

    public void setIdVenta(int idVenta) {
        this.idVenta = idVenta;
    }

    public Timestamp getFechaHora() {
        return fechaHora;
    }

    public void setFechaHora(Timestamp fechaHora) {
        this.fechaHora = fechaHora;
    }

    public BigDecimal getMontoTotalDecimal() {
        return montoTotal;
    }

    public void setMontoTotalDecimal(BigDecimal montoTotal) {
        this.montoTotal = MonedaUtil.redondearMoneda(montoTotal);
    }

    public double getMontoTotal() {
        return montoTotal.doubleValue();
    }

    public void setMontoTotal(double montoTotal) {
        this.montoTotal = MonedaUtil.redondearMoneda(montoTotal);
    }

    public int getCantidadItems() {
        return cantidadItems;
    }

    public void setCantidadItems(int cantidadItems) {
        this.cantidadItems = cantidadItems;
    }

    public String getMetodoPago() {
        return metodoPago;
    }

    public void setMetodoPago(String metodoPago) {
        this.metodoPago = metodoPago;
    }

    public String getEstadoPago() {
        return estadoPago;
    }

    public void setEstadoPago(String estadoPago) {
        this.estadoPago = estadoPago;
    }

    public Integer getIdCliente() {
        return idCliente;
    }

    public void setIdCliente(Integer idCliente) {
        this.idCliente = idCliente;
    }

    public String getNombreCliente() {
        return nombreCliente;
    }

    public void setNombreCliente(String nombreCliente) {
        this.nombreCliente = nombreCliente;
    }

    public BigDecimal getSaldoPendienteDecimal() {
        return saldoPendiente;
    }

    public void setSaldoPendienteDecimal(BigDecimal saldoPendiente) {
        this.saldoPendiente = MonedaUtil.redondearMoneda(saldoPendiente);
    }

    public double getSaldoPendiente() {
        return saldoPendiente.doubleValue();
    }

    public void setSaldoPendiente(double saldoPendiente) {
        this.saldoPendiente = MonedaUtil.redondearMoneda(saldoPendiente);
    }

    public String getReferenciaExternaMP() {
        return referenciaExternaMP;
    }

    public void setReferenciaExternaMP(String referenciaExternaMP) {
        this.referenciaExternaMP = referenciaExternaMP != null ? referenciaExternaMP : "";
    }

    public boolean estaAnulada() {
        return ESTADO_ANULADA.equalsIgnoreCase(this.estadoPago);
    }

    public BigDecimal getMontoRecibidoDecimal() {
        return montoRecibido;
    }

    public double getMontoRecibido() {
        return montoRecibido.doubleValue();
    }

    public void setMontoRecibidoDecimal(BigDecimal montoRecibido) {
        this.montoRecibido = MonedaUtil.maximoCeroMoneda(montoRecibido);
    }

    public BigDecimal getVueltoDecimal() {
        return vuelto;
    }

    public double getVuelto() {
        return vuelto.doubleValue();
    }

    public void setVueltoDecimal(BigDecimal vuelto) {
        this.vuelto = MonedaUtil.maximoCeroMoneda(vuelto);
    }

    public Integer getIdUsuario() {
        return idUsuario;
    }

    public void setIdUsuario(Integer idUsuario) {
        this.idUsuario = idUsuario;
    }

    public String getUsuarioNombre() {
        return usuarioNombre;
    }

    public void setUsuarioNombre(String usuarioNombre) {
        this.usuarioNombre = usuarioNombre != null ? usuarioNombre.trim() : "";
    }

    public Integer getIdTurno() {
        return idTurno;
    }

    public void setIdTurno(Integer idTurno) {
        this.idTurno = idTurno;
    }

    public String getMotivoAnulacion() {
        return motivoAnulacion;
    }

    public void setMotivoAnulacion(String motivoAnulacion) {
        this.motivoAnulacion = motivoAnulacion != null ? motivoAnulacion.trim() : "";
    }

    public Timestamp getFechaAnulacion() {
        return fechaAnulacion;
    }

    public void setFechaAnulacion(Timestamp fechaAnulacion) {
        this.fechaAnulacion = fechaAnulacion;
    }

    public String getUsuarioAnulacion() {
        return usuarioAnulacion;
    }

    public void setUsuarioAnulacion(String usuarioAnulacion) {
        this.usuarioAnulacion = usuarioAnulacion != null ? usuarioAnulacion.trim() : "";
    }

    public List<PagoVenta> getPagos() {
        return pagos;
    }

    public void setPagos(List<PagoVenta> pagos) {
        this.pagos = pagos != null ? pagos : new ArrayList<>();
    }

    public List<DetalleVenta> getDetalles() {
        return detalles;
    }

    public void setDetalles(List<DetalleVenta> detalles) {
        this.detalles = detalles != null ? detalles : new ArrayList<>();
        recalcularTotales();
    }
}
