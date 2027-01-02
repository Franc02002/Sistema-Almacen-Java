package almacen.modelo;

import almacen.util.MonedaUtil;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Clase de dominio que representa un Producto a la venta en el almacén.
 * Se identifica unívocamente por su código de barras.
 *
 * Cuenta con bandera explícita {@code esPesable} persistida en base de datos
 * y respalda precios y cantidades internamente con {@link BigDecimal}.
 */
public class Producto {

    private String codigoBarras;
    private String nombre;
    private String categoria;
    private BigDecimal precioUnitario;
    private BigDecimal precioCosto;
    private BigDecimal porcentajeGananciaObjetivo;
    private BigDecimal stockActual;
    private BigDecimal stockMinimo;
    private boolean esPesable;
    private boolean activo;

    public Producto() {
        this.codigoBarras = "";
        this.nombre = "";
        this.categoria = "General";
        this.precioUnitario = MonedaUtil.CERO_MONEDA;
        this.precioCosto = MonedaUtil.CERO_MONEDA;
        this.stockActual = MonedaUtil.CERO_PESO;
        this.stockMinimo = new BigDecimal("5.0000");
        this.esPesable = false;
        this.activo = true;
    }

    /**
     * Constructor de compatibilidad que infiere el valor inicial de
     * {@code esPesable} a partir de la categoría.
     */
    public Producto(String codigoBarras, String nombre, String categoria,
            double precioUnitario, double stockActual, double stockMinimo, boolean activo) {
        this(codigoBarras, nombre, categoria, precioUnitario, stockActual, stockMinimo,
                inferirPesablePorCategoria(categoria), activo);
    }

    /**
     * Constructor explícito con modalidad de venta ({@code esPesable}) definida sin
     * ambigüedades.
     */
    public Producto(String codigoBarras, String nombre, String categoria,
            double precioUnitario, double stockActual, double stockMinimo,
            boolean esPesable, boolean activo) {
        this(
                codigoBarras,
                nombre,
                categoria,
                MonedaUtil.redondearMoneda(precioUnitario),
                MonedaUtil.redondearPeso(stockActual),
                MonedaUtil.redondearPeso(stockMinimo),
                esPesable,
                activo);
    }

    public Producto(String codigoBarras, String nombre, String categoria,
            BigDecimal precioUnitario, BigDecimal stockActual, BigDecimal stockMinimo,
            boolean esPesable, boolean activo) {
        this(codigoBarras, nombre, categoria, precioUnitario, MonedaUtil.CERO_MONEDA,
                stockActual, stockMinimo, esPesable, activo);
    }

    public Producto(String codigoBarras, String nombre, String categoria,
            BigDecimal precioUnitario, BigDecimal precioCosto, BigDecimal stockActual,
            BigDecimal stockMinimo, boolean esPesable, boolean activo) {
        this(codigoBarras, nombre, categoria, precioUnitario, precioCosto, null,
                stockActual, stockMinimo, esPesable, activo);
    }

    public Producto(String codigoBarras, String nombre, String categoria,
            BigDecimal precioUnitario, BigDecimal precioCosto, BigDecimal porcentajeGananciaObjetivo,
            BigDecimal stockActual, BigDecimal stockMinimo, boolean esPesable, boolean activo) {
        this.codigoBarras = codigoBarras != null ? codigoBarras : "";
        this.nombre = nombre != null ? nombre : "";
        this.categoria = categoria != null ? categoria : "General";
        this.precioUnitario = MonedaUtil.redondearMoneda(precioUnitario);
        this.precioCosto = MonedaUtil.maximoCeroMoneda(precioCosto);
        this.porcentajeGananciaObjetivo = porcentajeGananciaObjetivo != null
                ? MonedaUtil.redondearMoneda(porcentajeGananciaObjetivo)
                : null;
        this.stockActual = MonedaUtil.redondearPeso(stockActual);
        this.stockMinimo = MonedaUtil.redondearPeso(stockMinimo);
        this.esPesable = esPesable;
        this.activo = activo;
    }

    /**
     * Calcula el precio de venta sugerido aplicando un porcentaje de recargo (markup) sobre el costo.
     * Ejemplo: costo $1000 con 35% de recargo -> $1350.00.
     */
    public static BigDecimal calcularPrecioVentaDesdeCostoYMargen(BigDecimal costo, BigDecimal porcentajeRecargo) {
        BigDecimal costoSeguro = MonedaUtil.maximoCeroMoneda(costo);
        if (costoSeguro.compareTo(BigDecimal.ZERO) <= 0) {
            return MonedaUtil.CERO_MONEDA;
        }
        BigDecimal recargo = porcentajeRecargo != null ? porcentajeRecargo : MonedaUtil.CERO_MONEDA;
        BigDecimal factor = BigDecimal.ONE.add(recargo.divide(MonedaUtil.CIEN, 6, RoundingMode.HALF_UP));
        return MonedaUtil.maximoCeroMoneda(costoSeguro.multiply(factor));
    }

    /**
     * Sugiere por defecto si una categoría suele venderse al peso (utilizado
     * únicamente como valor
     * inicial sugerido en la interfaz o migraciones cuando no se indicó
     * explícitamente).
     */
    public static boolean inferirPesablePorCategoria(String categoria) {
        if (categoria == null) {
            return false;
        }
        String catNorm = categoria.trim().toLowerCase();
        return catNorm.contains("kilo")
                || catNorm.contains("peso")
                || catNorm.contains("gramo")
                || catNorm.contains("carne")
                || catNorm.contains("carnicer")
                || catNorm.contains("fiambre")
                || catNorm.contains("fiambrer")
                || catNorm.contains("verdura")
                || catNorm.contains("fruta")
                || catNorm.equals("panadería")
                || catNorm.equals("panaderia")
                || catNorm.equals("panes")
                || catNorm.contains("queso")
                || catNorm.contains("granel");
    }

    /**
     * Determina si el producto se comercializa al peso ($/Kg) según su atributo
     * explícito.
     */
    public boolean esProductoPesable() {
        return this.esPesable;
    }

    public boolean isEsPesable() {
        return this.esPesable;
    }

    public void setEsPesable(boolean esPesable) {
        this.esPesable = esPesable;
    }

    public boolean esVentaPorKilo() {
        return esProductoPesable();
    }

    public boolean esVentaPorPesoGramos() {
        return esProductoPesable();
    }

    public boolean tieneStockBajo() {
        return this.stockActual.compareTo(this.stockMinimo) <= 0;
    }

    public String getStockFormateado() {
        if (esProductoPesable()) {
            return String.format("%.3f Kg", this.stockActual.doubleValue());
        }
        return String.format("%d u.", this.stockActual.setScale(0, RoundingMode.HALF_UP).intValue());
    }

    public String getCodigoBarras() {
        return codigoBarras;
    }

    public void setCodigoBarras(String codigoBarras) {
        this.codigoBarras = codigoBarras != null ? codigoBarras : "";
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre != null ? nombre : "";
    }

    public String getCategoria() {
        return categoria;
    }

    public void setCategoria(String categoria) {
        this.categoria = categoria != null ? categoria : "General";
    }

    public BigDecimal getPrecioUnitarioDecimal() {
        return precioUnitario;
    }

    public void setPrecioUnitarioDecimal(BigDecimal precioUnitario) {
        this.precioUnitario = MonedaUtil.redondearMoneda(precioUnitario);
    }

    public double getPrecioUnitario() {
        return precioUnitario.doubleValue();
    }

    public void setPrecioUnitario(double precioUnitario) {
        this.precioUnitario = MonedaUtil.redondearMoneda(precioUnitario);
    }

    public BigDecimal getPrecioCostoDecimal() {
        return precioCosto;
    }

    public double getPrecioCosto() {
        return precioCosto.doubleValue();
    }

    public void setPrecioCostoDecimal(BigDecimal precioCosto) {
        this.precioCosto = MonedaUtil.maximoCeroMoneda(precioCosto);
    }

    public void setPrecioCosto(double precioCosto) {
        this.precioCosto = MonedaUtil.maximoCeroMoneda(MonedaUtil.redondearMoneda(precioCosto));
    }

    public boolean tienePrecioCosto() {
        return this.precioCosto.compareTo(BigDecimal.ZERO) > 0;
    }

    /**
     * Ganancia unitaria en pesos (Precio Venta - Precio Costo).
     */
    public BigDecimal getGananciaUnitariaDecimal() {
        return MonedaUtil.redondearMoneda(this.precioUnitario.subtract(this.precioCosto));
    }

    /**
     * Porcentaje de recargo / margen sobre el precio de costo: {@code ((Venta - Costo) / Costo) * 100}.
     * Devuelve {@code 0.00} si no tiene precio de costo cargado.
     */
    public BigDecimal getPorcentajeMargenSobreCostoDecimal() {
        if (!tienePrecioCosto()) {
            return MonedaUtil.CERO_MONEDA;
        }
        return this.precioUnitario.subtract(this.precioCosto)
                .multiply(MonedaUtil.CIEN)
                .divide(this.precioCosto, MonedaUtil.ESCALA_MONEDA, RoundingMode.HALF_UP);
    }

    public double getPorcentajeMargenSobreCosto() {
        return getPorcentajeMargenSobreCostoDecimal().doubleValue();
    }

    /**
     * Devuelve el porcentaje de ganancia objetivo almacenado sin contaminación por redondeos;
     * si aún no fue fijado explícitamente, deriva el valor desde el margen actual.
     */
    public BigDecimal getPorcentajeGananciaObjetivoDecimal() {
        if (this.porcentajeGananciaObjetivo != null) {
            return this.porcentajeGananciaObjetivo;
        }
        return getPorcentajeMargenSobreCostoDecimal();
    }

    public BigDecimal getPorcentajeGananciaObjetivoGuardado() {
        return this.porcentajeGananciaObjetivo;
    }

    public void setPorcentajeGananciaObjetivoDecimal(BigDecimal porcentajeGananciaObjetivo) {
        this.porcentajeGananciaObjetivo = porcentajeGananciaObjetivo != null
                ? MonedaUtil.redondearMoneda(porcentajeGananciaObjetivo)
                : null;
    }

    public void recalcularPorcentajeGananciaObjetivoDesdePrecios() {
        if (tienePrecioCosto()) {
            this.porcentajeGananciaObjetivo = getPorcentajeMargenSobreCostoDecimal();
        } else {
            this.porcentajeGananciaObjetivo = null;
        }
    }

    public BigDecimal getStockActualDecimal() {
        return stockActual;
    }

    public void setStockActualDecimal(BigDecimal stockActual) {
        this.stockActual = MonedaUtil.redondearPeso(stockActual);
    }

    public double getStockActual() {
        return stockActual.doubleValue();
    }

    public void setStockActual(double stockActual) {
        this.stockActual = MonedaUtil.redondearPeso(stockActual);
    }

    public BigDecimal getStockMinimoDecimal() {
        return stockMinimo;
    }

    public void setStockMinimoDecimal(BigDecimal stockMinimo) {
        this.stockMinimo = MonedaUtil.redondearPeso(stockMinimo);
    }

    public double getStockMinimo() {
        return stockMinimo.doubleValue();
    }

    public void setStockMinimo(double stockMinimo) {
        this.stockMinimo = MonedaUtil.redondearPeso(stockMinimo);
    }

    public boolean isActivo() {
        return activo;
    }

    public void setActivo(boolean activo) {
        this.activo = activo;
    }
}
