package almacen.modelo;

import almacen.util.MonedaUtil;
import java.math.BigDecimal;

/**
 * Representa un tramo de pago individual dentro de una venta,
 * habilitando pagos simples y pagos mixtos (ejemplo: Efectivo + QR Mercado Pago).
 */
public class PagoVenta {

    private int idPagoVenta;
    private int idVenta;
    private String metodoPago;
    private BigDecimal monto;
    private String referenciaMp;

    public PagoVenta() {
        this(0, 0, "EFECTIVO", MonedaUtil.CERO_MONEDA, "");
    }

    public PagoVenta(String metodoPago, BigDecimal monto) {
        this(0, 0, metodoPago, monto, "");
    }

    public PagoVenta(String metodoPago, BigDecimal monto, String referenciaMp) {
        this(0, 0, metodoPago, monto, referenciaMp);
    }

    public PagoVenta(int idPagoVenta, int idVenta, String metodoPago, BigDecimal monto, String referenciaMp) {
        this.idPagoVenta = idPagoVenta;
        this.idVenta = idVenta;
        this.metodoPago = (metodoPago != null && !metodoPago.trim().isEmpty()) ? metodoPago.trim() : "EFECTIVO";
        this.monto = MonedaUtil.maximoCeroMoneda(monto);
        this.referenciaMp = referenciaMp != null ? referenciaMp.trim() : "";
    }

    public int getIdPagoVenta() {
        return idPagoVenta;
    }

    public void setIdPagoVenta(int idPagoVenta) {
        this.idPagoVenta = idPagoVenta;
    }

    public int getIdVenta() {
        return idVenta;
    }

    public void setIdVenta(int idVenta) {
        this.idVenta = idVenta;
    }

    public String getMetodoPago() {
        return metodoPago;
    }

    public void setMetodoPago(String metodoPago) {
        this.metodoPago = (metodoPago != null && !metodoPago.trim().isEmpty()) ? metodoPago.trim() : "EFECTIVO";
    }

    public BigDecimal getMontoDecimal() {
        return monto;
    }

    public double getMonto() {
        return monto.doubleValue();
    }

    public void setMontoDecimal(BigDecimal monto) {
        this.monto = MonedaUtil.maximoCeroMoneda(monto);
    }

    public String getReferenciaMp() {
        return referenciaMp;
    }

    public void setReferenciaMp(String referenciaMp) {
        this.referenciaMp = referenciaMp != null ? referenciaMp.trim() : "";
    }
}
