package almacen.modelo;

import java.sql.Timestamp;

/**
 * Representa un pago parcial o cancelación total realizado por un cliente deudor
 * sobre su cuenta corriente de tickets al "Fiado".
 */
public class PagoDeuda {

    private int idPago;
    private int idCliente;
    private String nombreCliente;
    private Timestamp fechaHora;
    private double montoEntregado;
    private String metodoPago;
    private double saldoAnterior;
    private double saldoRestante;
    private String observacion;

    public PagoDeuda() {
        this.idPago = 0;
        this.idCliente = 0;
        this.nombreCliente = "";
        this.fechaHora = new Timestamp(System.currentTimeMillis());
        this.montoEntregado = 0.0;
        this.metodoPago = "EFECTIVO";
        this.saldoAnterior = 0.0;
        this.saldoRestante = 0.0;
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

    public double getMontoEntregado() {
        return montoEntregado;
    }

    public void setMontoEntregado(double montoEntregado) {
        this.montoEntregado = montoEntregado;
    }

    public String getMetodoPago() {
        return metodoPago;
    }

    public void setMetodoPago(String metodoPago) {
        this.metodoPago = metodoPago;
    }

    public double getSaldoAnterior() {
        return saldoAnterior;
    }

    public void setSaldoAnterior(double saldoAnterior) {
        this.saldoAnterior = saldoAnterior;
    }

    public double getSaldoRestante() {
        return saldoRestante;
    }

    public void setSaldoRestante(double saldoRestante) {
        this.saldoRestante = saldoRestante;
    }

    public String getObservacion() {
        return observacion;
    }

    public void setObservacion(String observacion) {
        this.observacion = observacion;
    }
}
