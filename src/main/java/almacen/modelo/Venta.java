package almacen.modelo;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

/**
 * Representa una transacción de Venta en el almacén.
 * Soporta ventas al contado, cobros por QR Atendido de Mercado Pago (con trazabilidad de
 * {@code referenciaExternaMP}) y ventas al "FIADO" asociadas a un {@link ClienteDeudor}.
 */
public class Venta {

    private int idVenta;
    private Timestamp fechaHora;
    private double montoTotal;
    private int cantidadItems;
    private String metodoPago;
    private String estadoPago;
    private Integer idCliente;
    private String nombreCliente;
    private double saldoPendiente;
    private String referenciaExternaMP;
    private List<DetalleVenta> detalles;

    public Venta() {
        this.idVenta = 0;
        this.fechaHora = new Timestamp(System.currentTimeMillis());
        this.montoTotal = 0.0;
        this.cantidadItems = 0;
        this.metodoPago = "EFECTIVO";
        this.estadoPago = "PAGADA";
        this.idCliente = null;
        this.nombreCliente = "";
        this.saldoPendiente = 0.0;
        this.referenciaExternaMP = "";
        this.detalles = new ArrayList<>();
    }

    /**
     * Recorre todos los renglones de la venta para actualizar la sumatoria
     * del monto total y el total de ítems.
     */
    public void recalcularTotales() {
        double sumaMonto = 0.0;
        int sumaUnidades = 0;

        for (int i = 0; i < this.detalles.size(); i++) {
            DetalleVenta item = this.detalles.get(i);
            item.recalcularSubtotal();
            sumaMonto = sumaMonto + item.getSubtotal();
            sumaUnidades = sumaUnidades + item.getCantidad();
        }

        this.montoTotal = Math.round(sumaMonto * 100.0) / 100.0;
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

    public double getMontoTotal() {
        return montoTotal;
    }

    public void setMontoTotal(double montoTotal) {
        this.montoTotal = montoTotal;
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

    public double getSaldoPendiente() {
        return saldoPendiente;
    }

    public void setSaldoPendiente(double saldoPendiente) {
        this.saldoPendiente = saldoPendiente;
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
        this.detalles = detalles;
        recalcularTotales();
    }
}
