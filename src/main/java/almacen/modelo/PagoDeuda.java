package almacen.modelo;

import almacen.util.MonedaUtil;
import java.math.BigDecimal;
import java.sql.Timestamp;

/**
 * Representa un pago parcial o cancelación total realizado por un cliente deudor
 * sobre su cuenta corriente de tickets al "Fiado" con precisión {@link BigDecimal}.
 */
public class PagoDeuda {

    private int idPago;
    private int idCliente;
    private String nombreCliente;
    private Timestamp fechaHora;
    private BigDecimal montoEntregado;
    private String metodoPago;
    private BigDecimal saldoAnterior;
    private BigDecimal saldoRestante;
    private String observacion;

    public PagoDeuda() {
        this.idPago = 0;
        this.idCliente = 0;
        this.nombreCliente = "";
        this.fechaHora = new Timestamp(System.currentTimeMillis());
        this.montoEntregado = MonedaUtil.CERO_MONEDA;
        this.metodoPago = "EFECTIVO";
        this.saldoAnterior = MonedaUtil.CERO_MONEDA;
        this.saldoRestante = MonedaUtil.CERO_MONEDA;
        this.observacion = "";
    }

    public int getIdPago() {
        return idPago;
    }

    public void setIdPago(int idPago) {
        this.idPago = idPago;
    }

    public int getIdCliente() {
        return idCliente;
    }

    public void setIdCliente(int idCliente) {
        this.idCliente = idCliente;
    }

    public String getNombreCliente() {
        return nombreCliente;
    }

    public void setNombreCliente(String nombreCliente) {
        this.nombreCliente = nombreCliente;
    }

    public Timestamp getFechaHora() {
        return fechaHora;
    }

    public void setFechaHora(Timestamp fechaHora) {
        this.fechaHora = fechaHora;
    }

    public BigDecimal getMontoEntregadoDecimal() {
        return montoEntregado;
    }

    public void setMontoEntregadoDecimal(BigDecimal montoEntregado) {
        this.montoEntregado = MonedaUtil.redondearMoneda(montoEntregado);
    }

    public double getMontoEntregado() {
        return montoEntregado.doubleValue();
    }

    public void setMontoEntregado(double montoEntregado) {
        this.montoEntregado = MonedaUtil.redondearMoneda(montoEntregado);
    }

    public String getMetodoPago() {
        return metodoPago;
    }

    public void setMetodoPago(String metodoPago) {
        this.metodoPago = metodoPago;
    }

    public BigDecimal getSaldoAnteriorDecimal() {
        return saldoAnterior;
    }

    public void setSaldoAnteriorDecimal(BigDecimal saldoAnterior) {
        this.saldoAnterior = MonedaUtil.redondearMoneda(saldoAnterior);
    }

    public double getSaldoAnterior() {
        return saldoAnterior.doubleValue();
    }

    public void setSaldoAnterior(double saldoAnterior) {
        this.saldoAnterior = MonedaUtil.redondearMoneda(saldoAnterior);
    }

    public BigDecimal getSaldoRestanteDecimal() {
        return saldoRestante;
    }

    public void setSaldoRestanteDecimal(BigDecimal saldoRestante) {
        this.saldoRestante = MonedaUtil.redondearMoneda(saldoRestante);
    }

    public double getSaldoRestante() {
        return saldoRestante.doubleValue();
    }

    public void setSaldoRestante(double saldoRestante) {
        this.saldoRestante = MonedaUtil.redondearMoneda(saldoRestante);
    }

    public String getObservacion() {
        return observacion;
    }

    public void setObservacion(String observacion) {
        this.observacion = observacion;
    }
}
