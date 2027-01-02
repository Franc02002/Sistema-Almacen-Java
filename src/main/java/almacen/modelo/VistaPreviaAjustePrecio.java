package almacen.modelo;

import almacen.util.MonedaUtil;
import almacen.util.RedondeoComercialUtil;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Representa la simulación "Antes -> Calculado (sin redondeo) -> Final (redondeado)"
 * de un producto antes de confirmar un ajuste de precios/costos, manteniendo separado
 * el porcentaje de ganancia objetivo del margen real resultante tras el redondeo.
 */
public class VistaPreviaAjustePrecio {

    private final String codigoBarras;
    private final String nombre;
    private final String categoria;
    private final BigDecimal costoAntes;
    private final BigDecimal ventaAntes;
    private final BigDecimal margenAntesPct;
    private final BigDecimal costoDespues;
    private final BigDecimal ventaBrutaCalculada;
    private final BigDecimal ventaDespues;
    private final BigDecimal margenDespuesPct;
    private final BigDecimal porcentajeObjetivoAntes;
    private final BigDecimal porcentajeObjetivoDespues;
    private final ModoRedondeoPrecio modoRedondeo;
    private final boolean valido;
    private final String observacion;

    public VistaPreviaAjustePrecio(String codigoBarras, String nombre, String categoria,
                                   BigDecimal costoAntes, BigDecimal ventaAntes,
                                   BigDecimal costoDespues, BigDecimal ventaBrutaCalculada,
                                   BigDecimal ventaDespues,
                                   BigDecimal porcentajeObjetivoAntes, BigDecimal porcentajeObjetivoDespues,
                                   ModoRedondeoPrecio modoRedondeo,
                                   boolean valido, String observacion) {
        this.codigoBarras = codigoBarras != null ? codigoBarras : "";
        this.nombre = nombre != null ? nombre : "";
        this.categoria = categoria != null ? categoria : "";
        this.costoAntes = MonedaUtil.maximoCeroMoneda(costoAntes);
        this.ventaAntes = MonedaUtil.maximoCeroMoneda(ventaAntes);
        this.margenAntesPct = calcularMargenPct(this.costoAntes, this.ventaAntes);
        this.costoDespues = MonedaUtil.maximoCeroMoneda(costoDespues);
        this.ventaBrutaCalculada = MonedaUtil.redondearMoneda(ventaBrutaCalculada);
        this.ventaDespues = MonedaUtil.redondearMoneda(ventaDespues);
        this.margenDespuesPct = calcularMargenPct(this.costoDespues, this.ventaDespues);
        this.porcentajeObjetivoAntes = porcentajeObjetivoAntes != null
                ? MonedaUtil.redondearMoneda(porcentajeObjetivoAntes)
                : null;
        this.porcentajeObjetivoDespues = porcentajeObjetivoDespues != null
                ? MonedaUtil.redondearMoneda(porcentajeObjetivoDespues)
                : null;
        this.modoRedondeo = modoRedondeo != null ? modoRedondeo : ModoRedondeoPrecio.MAS_CERCANO;
        this.valido = valido;
        this.observacion = observacion != null ? observacion : "";
    }

    public static BigDecimal calcularMargenPct(BigDecimal costo, BigDecimal venta) {
        if (costo == null || costo.compareTo(BigDecimal.ZERO) <= 0 || venta == null) {
            return MonedaUtil.CERO_MONEDA;
        }
        return venta.subtract(costo)
                .multiply(MonedaUtil.CIEN)
                .divide(costo, MonedaUtil.ESCALA_MONEDA, RoundingMode.HALF_UP);
    }

    public static VistaPreviaAjustePrecio simular(Producto p, BigDecimal valor, ModoAjustePrecio modo) {
        return simular(p, valor, modo, ModoRedondeoPrecio.MAS_CERCANO);
    }

    /**
     * Fuente única de verdad para calcular el "Antes -> Calculado -> Final (redondeado)"
     * bajo cualquiera de los modos de ajuste y redondeo comercial, evitando el efecto
     * bola de nieve al conservar {@code porcentajeObjetivoDespues} en aumentos automáticos.
     */
    public static VistaPreviaAjustePrecio simular(Producto p, BigDecimal valor,
                                                  ModoAjustePrecio modo,
                                                  ModoRedondeoPrecio modoRedondeo) {
        BigDecimal costoAntes = p.getPrecioCostoDecimal();
        BigDecimal ventaAntes = p.getPrecioUnitarioDecimal();
        BigDecimal pctObjetivoAntes = p.tienePrecioCosto() ? p.getPorcentajeGananciaObjetivoDecimal() : null;
        ModoRedondeoPrecio redondeoActivo = (modoRedondeo != null) ? modoRedondeo : ModoRedondeoPrecio.MAS_CERCANO;

        if (modo == null || valor == null) {
            return new VistaPreviaAjustePrecio(p.getCodigoBarras(), p.getNombre(), p.getCategoria(),
                    costoAntes, ventaAntes, costoAntes, ventaAntes, ventaAntes,
                    pctObjetivoAntes, pctObjetivoAntes, redondeoActivo, false, "Parámetro inválido");
        }

        BigDecimal costoDespues = costoAntes;
        BigDecimal ventaBruta = ventaAntes;
        BigDecimal ventaDespues = ventaAntes;
        BigDecimal pctObjetivoDespues = pctObjetivoAntes;
        boolean valido = true;
        String obs = "OK";

        if (modo == ModoAjustePrecio.MANTENER_MARGEN_NUEVO_COSTO) {
            BigDecimal nuevoCosto = MonedaUtil.redondearMoneda(valor);
            if (nuevoCosto.compareTo(BigDecimal.ZERO) <= 0) {
                valido = false;
                obs = "El nuevo costo debe ser mayor a $0.00";
            } else if (!p.tienePrecioCosto()) {
                valido = false;
                obs = "Sin precio de compra base (cargue costo primero)";
            } else {
                costoDespues = nuevoCosto;
                ventaBruta = RedondeoComercialUtil.calcularPrecioBruto(nuevoCosto, pctObjetivoAntes);
                ventaDespues = RedondeoComercialUtil.redondearPrecioComercial(ventaBruta, nuevoCosto, redondeoActivo);
                // Conservar el porcentaje objetivo original (evita el efecto bola de nieve)
                pctObjetivoDespues = pctObjetivoAntes;
                if (ventaDespues.compareTo(BigDecimal.ZERO) <= 0) {
                    valido = false;
                    obs = "Precio de venta resultante <= $0.00";
                }
            }
        } else if (modo == ModoAjustePrecio.MANTENER_MARGEN_PORCENTAJE_COSTO) {
            boolean aumentar = valor.compareTo(BigDecimal.ZERO) >= 0;
            BigDecimal pctAbs = valor.abs();
            if (pctAbs.compareTo(BigDecimal.ZERO) <= 0) {
                valido = false;
                obs = "El porcentaje debe ser distinto de 0%";
            } else if (!aumentar && pctAbs.compareTo(MonedaUtil.CIEN) >= 0) {
                valido = false;
                obs = "La disminución debe ser menor al 100%";
            } else {
                if (p.tienePrecioCosto()) {
                    costoDespues = MonedaUtil.aplicarAjustePorcentual(costoAntes, pctAbs, aumentar);
                    ventaBruta = RedondeoComercialUtil.calcularPrecioBruto(costoDespues, pctObjetivoAntes);
                    ventaDespues = RedondeoComercialUtil.redondearPrecioComercial(
                            ventaBruta, costoDespues, redondeoActivo);
                    // Conservar intacto el porcentaje de ganancia objetivo
                    pctObjetivoDespues = pctObjetivoAntes;
                } else {
                    ventaBruta = MonedaUtil.aplicarAjustePorcentual(ventaAntes, pctAbs, aumentar);
                    ventaDespues = RedondeoComercialUtil.redondearPrecioComercial(
                            ventaBruta, MonedaUtil.CERO_MONEDA, redondeoActivo);
                    pctObjetivoDespues = null;
                    obs = "Sin costo base (ajusta venta)";
                }
                if (ventaDespues.compareTo(BigDecimal.ZERO) <= 0) {
                    valido = false;
                    obs = "Precio de venta resultante <= $0.00";
                }
            }
        } else if (modo == ModoAjustePrecio.SUMAR_MONTO) {
            BigDecimal monto = MonedaUtil.redondearMoneda(valor);
            if (monto.compareTo(BigDecimal.ZERO) <= 0) {
                valido = false;
                obs = "El monto a sumar debe ser mayor a $0.00";
            } else {
                ventaBruta = MonedaUtil.redondearMoneda(ventaAntes.add(monto));
                ventaDespues = ventaBruta;
                pctObjetivoDespues = p.tienePrecioCosto() ? calcularMargenPct(costoDespues, ventaDespues) : null;
            }
        } else if (modo == ModoAjustePrecio.RESTAR_MONTO) {
            BigDecimal monto = MonedaUtil.redondearMoneda(valor);
            if (monto.compareTo(BigDecimal.ZERO) <= 0) {
                valido = false;
                obs = "El monto a restar debe ser mayor a $0.00";
            } else {
                ventaBruta = MonedaUtil.redondearMoneda(ventaAntes.subtract(monto));
                ventaDespues = ventaBruta;
                if (ventaDespues.compareTo(BigDecimal.ZERO) <= 0) {
                    valido = false;
                    obs = "Precio de venta resultante <= $0.00";
                } else {
                    pctObjetivoDespues = p.tienePrecioCosto() ? calcularMargenPct(costoDespues, ventaDespues) : null;
                }
            }
        } else if (modo == ModoAjustePrecio.FIJAR_PRECIO) {
            BigDecimal fijo = MonedaUtil.redondearMoneda(valor);
            if (fijo.compareTo(BigDecimal.ZERO) <= 0) {
                valido = false;
                obs = "El precio fijo debe ser mayor a $0.00";
            } else {
                ventaBruta = fijo;
                ventaDespues = fijo;
                pctObjetivoDespues = p.tienePrecioCosto() ? calcularMargenPct(costoDespues, ventaDespues) : null;
            }
        }

        return new VistaPreviaAjustePrecio(
                p.getCodigoBarras(),
                p.getNombre(),
                p.getCategoria(),
                costoAntes,
                ventaAntes,
                costoDespues,
                ventaBruta,
                ventaDespues,
                pctObjetivoAntes,
                pctObjetivoDespues,
                redondeoActivo,
                valido,
                obs);
    }

    public String getCodigoBarras() {
        return codigoBarras;
    }

    public String getNombre() {
        return nombre;
    }

    public String getCategoria() {
        return categoria;
    }

    public BigDecimal getCostoAntes() {
        return costoAntes;
    }

    public BigDecimal getVentaAntes() {
        return ventaAntes;
    }

    public BigDecimal getMargenAntesPct() {
        return margenAntesPct;
    }

    public BigDecimal getCostoDespues() {
        return costoDespues;
    }

    public BigDecimal getVentaBrutaCalculada() {
        return ventaBrutaCalculada;
    }

    public BigDecimal getVentaDespues() {
        return ventaDespues;
    }

    public BigDecimal getMargenDespuesPct() {
        return margenDespuesPct;
    }

    public BigDecimal getPorcentajeObjetivoAntes() {
        return porcentajeObjetivoAntes;
    }

    public BigDecimal getPorcentajeObjetivoDespues() {
        return porcentajeObjetivoDespues;
    }

    public ModoRedondeoPrecio getModoRedondeo() {
        return modoRedondeo;
    }

    public boolean isValido() {
        return valido;
    }

    public String getObservacion() {
        return observacion;
    }

    public boolean tieneCostoAntes() {
        return costoAntes.compareTo(BigDecimal.ZERO) > 0;
    }

    public boolean tieneCostoDespues() {
        return costoDespues.compareTo(BigDecimal.ZERO) > 0;
    }
}
