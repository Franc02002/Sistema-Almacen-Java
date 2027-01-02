package almacen.modelo;

import almacen.util.GestorPromociones;
import almacen.util.MonedaUtil;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Representa un renglón (ítem) dentro de una Venta con precisión decimal exacta
 * ({@link BigDecimal}).
 * Soporta tanto productos vendidos por unidad (con descuentos promocionales
 * automáticos)
 * como productos pesables calculados por monto en pesos ($).
 */
public class DetalleVenta {

    private static final BigDecimal PORCENTAJE_DTO_PROMO = new BigDecimal("8.00");

    private int idDetalle;
    private int idVenta;
    private String codigoBarras;
    private String nombreProducto;
    private String categoria;
    private int cantidad;
    private BigDecimal kilosVendidos;
    private int gramosVendidos;
    private BigDecimal precioUnitarioHistorico;
    private BigDecimal costoUnitarioHistorico;
    private BigDecimal costoTotal;
    private BigDecimal porcentajeDescuento;
    private BigDecimal montoDescuento;
    private BigDecimal subtotal;

    public DetalleVenta() {
        this.idDetalle = 0;
        this.idVenta = 0;
        this.codigoBarras = "";
        this.nombreProducto = "";
        this.categoria = "";
        this.cantidad = 0;
        this.kilosVendidos = MonedaUtil.CERO_PESO;
        this.gramosVendidos = 0;
        this.precioUnitarioHistorico = MonedaUtil.CERO_MONEDA;
        this.costoUnitarioHistorico = MonedaUtil.CERO_MONEDA;
        this.costoTotal = MonedaUtil.CERO_MONEDA;
        this.porcentajeDescuento = MonedaUtil.CERO_MONEDA;
        this.montoDescuento = MonedaUtil.CERO_MONEDA;
        this.subtotal = MonedaUtil.CERO_MONEDA;
    }

    public DetalleVenta(String codigoBarras, String nombreProducto, int cantidad, double precioUnitarioHistorico) {
        this(codigoBarras, nombreProducto, "", cantidad, precioUnitarioHistorico);
    }

    public DetalleVenta(String codigoBarras, String nombreProducto, String categoria, int cantidad,
            double precioUnitarioHistorico) {
        this(
                codigoBarras,
                nombreProducto,
                categoria,
                cantidad,
                MonedaUtil.maximoCeroMoneda(MonedaUtil.redondearMoneda(precioUnitarioHistorico)));
    }

    public DetalleVenta(String codigoBarras, String nombreProducto, String categoria,
            int cantidad, BigDecimal precioUnitarioHistorico) {
        this.idDetalle = 0;
        this.idVenta = 0;
        this.codigoBarras = codigoBarras != null ? codigoBarras : "";
        this.nombreProducto = nombreProducto != null ? nombreProducto : "";
        this.categoria = categoria != null ? categoria.trim() : "";
        this.cantidad = Math.max(0, cantidad);
        this.kilosVendidos = MonedaUtil.CERO_PESO;
        this.gramosVendidos = 0;
        this.precioUnitarioHistorico = MonedaUtil.maximoCeroMoneda(precioUnitarioHistorico);
        this.costoUnitarioHistorico = MonedaUtil.CERO_MONEDA;
        this.costoTotal = MonedaUtil.CERO_MONEDA;
        this.porcentajeDescuento = MonedaUtil.CERO_MONEDA;
        this.montoDescuento = MonedaUtil.CERO_MONEDA;
        this.subtotal = MonedaUtil.CERO_MONEDA;
        recalcularSubtotal();
    }

    public static DetalleVenta crearDetallePorMontoPesable(
            String codigoBarras,
            String nombreBase,
            double montoPagadoPesos,
            double precioPorKilo,
            double kilosInferidos,
            int gramosInferidos) {
        return crearDetallePorMontoPesableDecimal(
                codigoBarras,
                nombreBase,
                MonedaUtil.redondearMoneda(montoPagadoPesos),
                MonedaUtil.redondearMoneda(precioPorKilo),
                MonedaUtil.redondearPeso(kilosInferidos),
                gramosInferidos);
    }

    public static DetalleVenta crearDetallePorMontoPesableDecimal(
            String codigoBarras,
            String nombreBase,
            BigDecimal montoPagadoPesos,
            BigDecimal precioPorKilo,
            BigDecimal kilosInferidos,
            int gramosInferidos) {
        DetalleVenta d = new DetalleVenta();
        d.codigoBarras = codigoBarras != null ? codigoBarras : "";
        d.cantidad = 1;
        d.precioUnitarioHistorico = MonedaUtil.maximoCeroMoneda(precioPorKilo);
        d.kilosVendidos = MonedaUtil.maximoCeroPeso(kilosInferidos);
        d.gramosVendidos = Math.max(0, gramosInferidos);
        d.porcentajeDescuento = MonedaUtil.CERO_MONEDA;
        d.montoDescuento = MonedaUtil.CERO_MONEDA;
        d.subtotal = MonedaUtil.maximoCeroMoneda(montoPagadoPesos);
        d.nombreProducto = String.format("%s (%.3f Kg / %d gr)",
                nombreBase, d.kilosVendidos.doubleValue(), d.gramosVendidos);
        return d;
    }

    public boolean aplicaDescuentoPromocional() {
        if (esItemPorPeso() || this.categoria == null || this.cantidad <= 0) {
            return false;
        }
        return GestorPromociones.obtenerPorcentajeDescuento(this.categoria, this.cantidad)
                .compareTo(BigDecimal.ZERO) > 0;
    }

    public boolean tieneDescuentoAplicado() {
        return this.porcentajeDescuento.compareTo(BigDecimal.ZERO) > 0
                && this.montoDescuento.compareTo(BigDecimal.ZERO) > 0;
    }

    public void recalcularSubtotal() {
        if (esItemPorPeso()) {
            this.porcentajeDescuento = MonedaUtil.CERO_MONEDA;
            this.montoDescuento = MonedaUtil.CERO_MONEDA;
            BigDecimal precioSeguro = MonedaUtil.maximoCeroMoneda(this.precioUnitarioHistorico);
            if (this.subtotal.compareTo(BigDecimal.ZERO) <= 0 && this.kilosVendidos.compareTo(BigDecimal.ZERO) > 0) {
                this.subtotal = MonedaUtil.maximoCeroMoneda(this.kilosVendidos.multiply(precioSeguro));
            } else if (this.subtotal.compareTo(BigDecimal.ZERO) <= 0 && this.gramosVendidos > 0) {
                BigDecimal kilosDeGramos = BigDecimal.valueOf(this.gramosVendidos)
                        .divide(MonedaUtil.MIL, MonedaUtil.ESCALA_PESO_KG, RoundingMode.HALF_UP);
                this.subtotal = MonedaUtil.maximoCeroMoneda(kilosDeGramos.multiply(precioSeguro));
            }
            if (this.idDetalle == 0) {
                this.costoTotal = MonedaUtil.maximoCeroMoneda(
                        getCantidadParaDescuentoStockDecimal().multiply(this.costoUnitarioHistorico));
            }
        } else {
            if ((this.categoria == null || this.categoria.isEmpty())
                    && this.subtotal.compareTo(BigDecimal.ZERO) > 0
                    && this.idDetalle > 0) {
                return;
            }
            int cantSegura = Math.max(0, this.cantidad);
            BigDecimal precioSeguro = MonedaUtil.maximoCeroMoneda(this.precioUnitarioHistorico);
            BigDecimal subtotalBruto = precioSeguro
                    .multiply(BigDecimal.valueOf(cantSegura))
                    .setScale(MonedaUtil.ESCALA_MONEDA, RoundingMode.HALF_UP);

            this.porcentajeDescuento = GestorPromociones.obtenerPorcentajeDescuento(this.categoria, cantSegura);

            BigDecimal pctSeguro = this.porcentajeDescuento;
            if (pctSeguro.compareTo(BigDecimal.ZERO) < 0) {
                pctSeguro = MonedaUtil.CERO_MONEDA;
            } else if (pctSeguro.compareTo(MonedaUtil.CIEN) > 0) {
                pctSeguro = MonedaUtil.CIEN;
            }

            this.montoDescuento = subtotalBruto
                    .multiply(pctSeguro)
                    .divide(MonedaUtil.CIEN, MonedaUtil.ESCALA_MONEDA, RoundingMode.HALF_UP);
            this.subtotal = MonedaUtil.maximoCeroMoneda(subtotalBruto.subtract(this.montoDescuento));
            if (this.idDetalle == 0) {
                this.costoTotal = MonedaUtil.maximoCeroMoneda(
                        this.costoUnitarioHistorico.multiply(BigDecimal.valueOf(cantSegura)));
            }
        }
    }

    public boolean esItemPorPeso() {
        return this.kilosVendidos.compareTo(BigDecimal.ZERO) > 0 || this.gramosVendidos > 0;
    }

    public BigDecimal getCantidadParaDescuentoStockDecimal() {
        if (this.kilosVendidos.compareTo(BigDecimal.ZERO) > 0) {
            return this.kilosVendidos;
        }
        if (this.gramosVendidos > 0) {
            return BigDecimal.valueOf(this.gramosVendidos)
                    .divide(MonedaUtil.MIL, MonedaUtil.ESCALA_PESO_KG, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf(this.cantidad).setScale(MonedaUtil.ESCALA_PESO_KG, RoundingMode.HALF_UP);
    }

    public double getCantidadParaDescuentoStock() {
        return getCantidadParaDescuentoStockDecimal().doubleValue();
    }

    public int getIdDetalle() {
        return idDetalle;
    }

    public void setIdDetalle(int idDetalle) {
        this.idDetalle = idDetalle;
    }

    public int getIdVenta() {
        return idVenta;
    }

    public void setIdVenta(int idVenta) {
        this.idVenta = idVenta;
    }

    public String getCodigoBarras() {
        return codigoBarras;
    }

    public void setCodigoBarras(String codigoBarras) {
        this.codigoBarras = codigoBarras != null ? codigoBarras : "";
    }

    public String getNombreProducto() {
        return nombreProducto;
    }

    public void setNombreProducto(String nombreProducto) {
        this.nombreProducto = nombreProducto != null ? nombreProducto : "";
    }

    public String getCategoria() {
        return categoria;
    }

    public void setCategoria(String categoria) {
        this.categoria = categoria != null ? categoria.trim() : "";
        if (!esItemPorPeso() && this.idDetalle == 0) {
            recalcularSubtotal();
        }
    }

    public int getCantidad() {
        return cantidad;
    }

    public void setCantidad(int cantidad) {
        this.cantidad = Math.max(0, cantidad);
        if (!esItemPorPeso()) {
            recalcularSubtotal();
        }
    }

    public BigDecimal getKilosVendidosDecimal() {
        return kilosVendidos;
    }

    public void setKilosVendidosDecimal(BigDecimal kilosVendidos) {
        this.kilosVendidos = MonedaUtil.maximoCeroPeso(kilosVendidos);
    }

    public double getKilosVendidos() {
        return kilosVendidos.doubleValue();
    }

    public void setKilosVendidos(double kilosVendidos) {
        this.kilosVendidos = MonedaUtil.maximoCeroPeso(MonedaUtil.redondearPeso(kilosVendidos));
    }

    public int getGramosVendidos() {
        return gramosVendidos;
    }

    public void setGramosVendidos(int gramosVendidos) {
        this.gramosVendidos = Math.max(0, gramosVendidos);
        if (this.kilosVendidos.compareTo(BigDecimal.ZERO) <= 0 && this.gramosVendidos > 0) {
            this.kilosVendidos = BigDecimal.valueOf(this.gramosVendidos)
                    .divide(MonedaUtil.MIL, MonedaUtil.ESCALA_PESO_KG, RoundingMode.HALF_UP);
        }
    }

    public BigDecimal getPrecioUnitarioHistoricoDecimal() {
        return precioUnitarioHistorico;
    }

    public void setPrecioUnitarioHistoricoDecimal(BigDecimal precioUnitarioHistorico) {
        this.precioUnitarioHistorico = MonedaUtil.maximoCeroMoneda(precioUnitarioHistorico);
    }

    public double getPrecioUnitarioHistorico() {
        return precioUnitarioHistorico.doubleValue();
    }

    public void setPrecioUnitarioHistorico(double precioUnitarioHistorico) {
        this.precioUnitarioHistorico = MonedaUtil.maximoCeroMoneda(MonedaUtil.redondearMoneda(precioUnitarioHistorico));
    }

    public BigDecimal getCostoUnitarioHistoricoDecimal() {
        return costoUnitarioHistorico;
    }

    public double getCostoUnitarioHistorico() {
        return costoUnitarioHistorico.doubleValue();
    }

    public void setCostoUnitarioHistoricoDecimal(BigDecimal costoUnitarioHistorico) {
        this.costoUnitarioHistorico = MonedaUtil.maximoCeroMoneda(costoUnitarioHistorico);
        if (this.idDetalle == 0) {
            if (esItemPorPeso()) {
                this.costoTotal = MonedaUtil.maximoCeroMoneda(
                        getCantidadParaDescuentoStockDecimal().multiply(this.costoUnitarioHistorico));
            } else {
                this.costoTotal = MonedaUtil.maximoCeroMoneda(
                        this.costoUnitarioHistorico.multiply(BigDecimal.valueOf(Math.max(0, this.cantidad))));
            }
        }
    }

    public BigDecimal getCostoTotalDecimal() {
        return costoTotal;
    }

    public double getCostoTotal() {
        return costoTotal.doubleValue();
    }

    public void setCostoTotalDecimal(BigDecimal costoTotal) {
        this.costoTotal = MonedaUtil.maximoCeroMoneda(costoTotal);
    }

    public BigDecimal getGananciaNetaDecimal() {
        return MonedaUtil.redondearMoneda(this.subtotal.subtract(this.costoTotal));
    }

    public BigDecimal getPorcentajeDescuentoDecimal() {
        return porcentajeDescuento;
    }

    public double getPorcentajeDescuento() {
        return porcentajeDescuento.doubleValue();
    }

    public BigDecimal getMontoDescuentoDecimal() {
        return montoDescuento;
    }

    public double getMontoDescuento() {
        return montoDescuento.doubleValue();
    }

    public BigDecimal getSubtotalDecimal() {
        return subtotal;
    }

    public void setSubtotalDecimal(BigDecimal subtotal) {
        this.subtotal = MonedaUtil.maximoCeroMoneda(subtotal);
    }

    public double getSubtotal() {
        return subtotal.doubleValue();
    }

    public void setSubtotal(double subtotal) {
        this.subtotal = MonedaUtil.maximoCeroMoneda(MonedaUtil.redondearMoneda(subtotal));
    }
}
