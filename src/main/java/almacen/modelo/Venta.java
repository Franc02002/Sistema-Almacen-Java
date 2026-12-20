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
    private List<DetalleVenta> detalles;

    public Venta() {
        this.idVenta = 0;
        this.fechaHora = new Timestamp(System.currentTimeMillis());
        this.montoTotal = MonedaUtil.CERO_MONEDA;
        this.cantidadItems = 0;
        this.metodoPago = "EFECTIVO";
        this.estadoPago = "PAGADA";
        this.idCliente = null;
        this.nombreCliente = "";
        this.saldoPendiente = MonedaUtil.CERO_MONEDA;
        this.referenciaExternaMP = "";
        this.detalles = new ArrayList<>();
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

    public List<DetalleVenta> getDetalles() {
        return detalles;
    }

    public void setDetalles(List<DetalleVenta> detalles) {
        this.detalles = detalles != null ? detalles : new ArrayList<>();
        recalcularTotales();
    }
}
