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
    private BigDecimal stockActual;
    private BigDecimal stockMinimo;
    private boolean esPesable;
    private boolean activo;

    public Producto() {
        this.codigoBarras = "";
        this.nombre = "";
        this.categoria = "General";
        this.precioUnitario = MonedaUtil.CERO_MONEDA;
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
        this.codigoBarras = codigoBarras != null ? codigoBarras : "";
        this.nombre = nombre != null ? nombre : "";
        this.categoria = categoria != null ? categoria : "General";
        this.precioUnitario = MonedaUtil.redondearMoneda(precioUnitario);
        this.stockActual = MonedaUtil.redondearPeso(stockActual);
        this.stockMinimo = MonedaUtil.redondearPeso(stockMinimo);
        this.esPesable = esPesable;
        this.activo = activo;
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
