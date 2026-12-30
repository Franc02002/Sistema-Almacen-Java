package almacen.modelo;

import almacen.util.MonedaUtil;
import java.math.BigDecimal;
import java.sql.Timestamp;

/**
 * Movimiento manual de efectivo dentro de un turno de caja
 * (ingresos de cambio, retiros del dueño, pagos a proveedores, etc.).
 */
public class MovimientoCaja {

    public static final String TIPO_INGRESO = "INGRESO";
    public static final String TIPO_EGRESO = "EGRESO";

    private int idMovimiento;
    private int idTurno;
    private Timestamp fechaHora;
    private String tipo;
    private BigDecimal monto;
    private String concepto;
    private String usuario;

    public MovimientoCaja() {
        this.tipo = TIPO_INGRESO;
        this.monto = MonedaUtil.CERO_MONEDA;
        this.concepto = "";
        this.usuario = "";
    }

    public MovimientoCaja(int idMovimiento, int idTurno, Timestamp fechaHora,
                          String tipo, BigDecimal monto, String concepto, String usuario) {
        this.idMovimiento = idMovimiento;
        this.idTurno = idTurno;
        this.fechaHora = fechaHora;
        this.tipo = TIPO_EGRESO.equalsIgnoreCase(tipo) ? TIPO_EGRESO : TIPO_INGRESO;
        this.monto = MonedaUtil.maximoCeroMoneda(monto);
        this.concepto = concepto != null ? concepto.trim() : "";
        this.usuario = usuario != null ? usuario.trim() : "";
    }

    public int getIdMovimiento() {
        return idMovimiento;
    }

    public void setIdMovimiento(int idMovimiento) {
        this.idMovimiento = idMovimiento;
    }

    public int getIdTurno() {
        return idTurno;
    }

    public void setIdTurno(int idTurno) {
        this.idTurno = idTurno;
    }

    public Timestamp getFechaHora() {
        return fechaHora;
    }

    public void setFechaHora(Timestamp fechaHora) {
        this.fechaHora = fechaHora;
    }

    public String getTipo() {
        return tipo;
    }

    public void setTipo(String tipo) {
        this.tipo = TIPO_EGRESO.equalsIgnoreCase(tipo) ? TIPO_EGRESO : TIPO_INGRESO;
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

    public String getConcepto() {
        return concepto;
    }

    public void setConcepto(String concepto) {
        this.concepto = concepto != null ? concepto.trim() : "";
    }

    public String getUsuario() {
        return usuario;
    }

    public void setUsuario(String usuario) {
        this.usuario = usuario != null ? usuario.trim() : "";
    }
}
