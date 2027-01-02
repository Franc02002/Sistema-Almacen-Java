package almacen.modelo;

import almacen.util.MonedaUtil;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Resumen consolidado del arqueo de un turno de caja:
 * desglose de ventas por medio de pago, cobros de cuentas corrientes (fiados),
 * ingresos/egresos manuales de caja y efectivo esperado en cajón.
 */
public class ResumenArqueoCaja {

    private CajaTurno turno;
    private int cantidadVentasValidas;
    private int cantidadVentasAnuladas;
    private BigDecimal totalVentasValidas;
    private Map<String, BigDecimal> ventasPorMedio;
    private Map<String, BigDecimal> cobrosFiadoPorMedio;
    private BigDecimal ingresosManuales;
    private BigDecimal egresosManuales;
    private BigDecimal efectivoEsperado;
    private int cantidadPagosTransferenciaQr;
    private BigDecimal montoPagosTransferenciaQr;

    public ResumenArqueoCaja(CajaTurno turno) {
        this.turno = turno;
        this.totalVentasValidas = MonedaUtil.CERO_MONEDA;
        this.ventasPorMedio = new LinkedHashMap<>();
        this.cobrosFiadoPorMedio = new LinkedHashMap<>();
        this.ingresosManuales = MonedaUtil.CERO_MONEDA;
        this.egresosManuales = MonedaUtil.CERO_MONEDA;
        this.efectivoEsperado = MonedaUtil.CERO_MONEDA;
        this.cantidadPagosTransferenciaQr = 0;
        this.montoPagosTransferenciaQr = MonedaUtil.CERO_MONEDA;
    }

    public CajaTurno getTurno() {
        return turno;
    }

    public int getCantidadVentasValidas() {
        return cantidadVentasValidas;
    }

    public void setCantidadVentasValidas(int cantidadVentasValidas) {
        this.cantidadVentasValidas = cantidadVentasValidas;
    }

    public int getCantidadVentasAnuladas() {
        return cantidadVentasAnuladas;
    }

    public void setCantidadVentasAnuladas(int cantidadVentasAnuladas) {
        this.cantidadVentasAnuladas = cantidadVentasAnuladas;
    }

    public BigDecimal getTotalVentasValidasDecimal() {
        return totalVentasValidas;
    }

    public void setTotalVentasValidasDecimal(BigDecimal totalVentasValidas) {
        this.totalVentasValidas = MonedaUtil.redondearMoneda(totalVentasValidas);
    }

    public Map<String, BigDecimal> getVentasPorMedio() {
        return ventasPorMedio;
    }

    public Map<String, BigDecimal> getCobrosFiadoPorMedio() {
        return cobrosFiadoPorMedio;
    }

    public BigDecimal getIngresosManualesDecimal() {
        return ingresosManuales;
    }

    public void setIngresosManualesDecimal(BigDecimal ingresosManuales) {
        this.ingresosManuales = MonedaUtil.redondearMoneda(ingresosManuales);
    }

    public BigDecimal getEgresosManualesDecimal() {
        return egresosManuales;
    }

    public void setEgresosManualesDecimal(BigDecimal egresosManuales) {
        this.egresosManuales = MonedaUtil.redondearMoneda(egresosManuales);
    }

    public BigDecimal getEfectivoEsperadoDecimal() {
        return efectivoEsperado;
    }

    public void setEfectivoEsperadoDecimal(BigDecimal efectivoEsperado) {
        this.efectivoEsperado = MonedaUtil.redondearMoneda(efectivoEsperado);
    }

    public BigDecimal getTotalCobrosFiadoDecimal() {
        BigDecimal total = MonedaUtil.CERO_MONEDA;
        for (BigDecimal val : cobrosFiadoPorMedio.values()) {
            total = total.add(val);
        }
        return MonedaUtil.redondearMoneda(total);
    }

    public BigDecimal getVentasEfectivoDecimal() {
        return MonedaUtil.redondearMoneda(ventasPorMedio.getOrDefault("EFECTIVO", MonedaUtil.CERO_MONEDA));
    }

    public BigDecimal getCobrosFiadoEfectivoDecimal() {
        return MonedaUtil.redondearMoneda(cobrosFiadoPorMedio.getOrDefault("EFECTIVO", MonedaUtil.CERO_MONEDA));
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

    public void setMontoPagosTransferenciaQrDecimal(BigDecimal montoPagosTransferenciaQr) {
        this.montoPagosTransferenciaQr = MonedaUtil.maximoCeroMoneda(montoPagosTransferenciaQr);
    }
}
