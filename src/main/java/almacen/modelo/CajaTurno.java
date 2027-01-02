package almacen.modelo;

import almacen.util.MonedaUtil;
import java.math.BigDecimal;
import java.sql.Timestamp;

/**
 * Representa un turno operativo de Caja (apertura, arqueo y cierre).
 */
public class CajaTurno {

    public static final String ESTADO_ABIERTA = "ABIERTA";
    public static final String ESTADO_CERRADA = "CERRADA";

    private int idTurno;
    private Integer idUsuarioApertura;
    private String usuarioApertura;
    private Timestamp fechaApertura;
    private BigDecimal montoInicialEfectivo;
    private String estado;
    private Integer idUsuarioCierre;
    private String usuarioCierre;
    private Timestamp fechaCierre;
    private BigDecimal efectivoEsperado;
    private BigDecimal efectivoContado;
    private BigDecimal diferencia;
    private String observacionCierre;
    private int cantidadPagosTransferenciaQr;
    private BigDecimal montoPagosTransferenciaQr;

    public CajaTurno() {
        this.montoInicialEfectivo = MonedaUtil.CERO_MONEDA;
        this.estado = ESTADO_ABIERTA;
        this.usuarioApertura = "";
        this.usuarioCierre = "";
        this.efectivoEsperado = MonedaUtil.CERO_MONEDA;
        this.efectivoContado = MonedaUtil.CERO_MONEDA;
        this.diferencia = MonedaUtil.CERO_MONEDA;
        this.observacionCierre = "";
        this.cantidadPagosTransferenciaQr = 0;
        this.montoPagosTransferenciaQr = MonedaUtil.CERO_MONEDA;
    }

    public boolean estaAbierta() {
        return ESTADO_ABIERTA.equalsIgnoreCase(this.estado);
    }

    public int getIdTurno() {
        return idTurno;
    }

    public void setIdTurno(int idTurno) {
        this.idTurno = idTurno;
    }

    public Integer getIdUsuarioApertura() {
        return idUsuarioApertura;
    }

    public void setIdUsuarioApertura(Integer idUsuarioApertura) {
        this.idUsuarioApertura = idUsuarioApertura;
    }

    public String getUsuarioApertura() {
        return usuarioApertura;
    }

    public void setUsuarioApertura(String usuarioApertura) {
        this.usuarioApertura = usuarioApertura != null ? usuarioApertura.trim() : "";
    }

    public Timestamp getFechaApertura() {
        return fechaApertura;
    }

    public void setFechaApertura(Timestamp fechaApertura) {
        this.fechaApertura = fechaApertura;
    }

    public BigDecimal getMontoInicialEfectivoDecimal() {
        return montoInicialEfectivo;
    }

    public double getMontoInicialEfectivo() {
        return montoInicialEfectivo.doubleValue();
    }

    public void setMontoInicialEfectivoDecimal(BigDecimal montoInicialEfectivo) {
        this.montoInicialEfectivo = MonedaUtil.maximoCeroMoneda(montoInicialEfectivo);
    }

    public String getEstado() {
        return estado;
    }

    public void setEstado(String estado) {
        this.estado = estado != null ? estado.trim() : ESTADO_ABIERTA;
    }

    public Integer getIdUsuarioCierre() {
        return idUsuarioCierre;
    }

    public void setIdUsuarioCierre(Integer idUsuarioCierre) {
        this.idUsuarioCierre = idUsuarioCierre;
    }

    public String getUsuarioCierre() {
        return usuarioCierre;
    }

    public void setUsuarioCierre(String usuarioCierre) {
        this.usuarioCierre = usuarioCierre != null ? usuarioCierre.trim() : "";
    }

    public Timestamp getFechaCierre() {
        return fechaCierre;
    }

    public void setFechaCierre(Timestamp fechaCierre) {
        this.fechaCierre = fechaCierre;
    }

    public BigDecimal getEfectivoEsperadoDecimal() {
        return efectivoEsperado;
    }

    public double getEfectivoEsperado() {
        return efectivoEsperado.doubleValue();
    }

    public void setEfectivoEsperadoDecimal(BigDecimal efectivoEsperado) {
        this.efectivoEsperado = MonedaUtil.redondearMoneda(efectivoEsperado);
    }

    public BigDecimal getEfectivoContadoDecimal() {
        return efectivoContado;
    }

    public double getEfectivoContado() {
        return efectivoContado.doubleValue();
    }

    public void setEfectivoContadoDecimal(BigDecimal efectivoContado) {
        this.efectivoContado = MonedaUtil.redondearMoneda(efectivoContado);
    }

    public BigDecimal getDiferenciaDecimal() {
        return diferencia;
    }

    public double getDiferencia() {
        return diferencia.doubleValue();
    }

    public void setDiferenciaDecimal(BigDecimal diferencia) {
        this.diferencia = MonedaUtil.redondearMoneda(diferencia);
    }

    public String getObservacionCierre() {
        return observacionCierre;
    }

    public void setObservacionCierre(String observacionCierre) {
        this.observacionCierre = observacionCierre != null ? observacionCierre.trim() : "";
    }

    public int getCantidadPagosTransferenciaQr() {
        return cantidadPagosTransferenciaQr;
    }

    public void setCantidadPagosTransferenciaQr(int cantidadPagosTransferenciaQr) {
        this.cantidadPagosTransferenciaQr = Math.max(0, cantidadPagosTransferenciaQr);
    }

    public BigDecimal getMontoPagosTransferenciaQrDecimal() {
        return montoPagosTransferenciaQr;
    }

    public double getMontoPagosTransferenciaQr() {
        return montoPagosTransferenciaQr.doubleValue();
    }

    public void setMontoPagosTransferenciaQrDecimal(BigDecimal montoPagosTransferenciaQr) {
        this.montoPagosTransferenciaQr = MonedaUtil.maximoCeroMoneda(montoPagosTransferenciaQr);
    }
}
