package almacen.modelo;

/**
 * Clase de dominio que representa un Producto a la venta en el almacén.
 * Se identifica unívocamente por su código de barras.
 *
 * Para productos pesables (Carnicería, Fiambres, Verdulería, Panadería, Quesos,
 * Granel, etc.):
 * - {@code precioUnitario} representa el Precio por Kilo configurado en la base
 * de datos ($/Kg).
 * - {@code stockActual} y {@code stockMinimo} se expresan en Kilos con soporte
 * para fracciones
 * decimales (ej. 12.500 Kg), permitiendo descontar la fracción exacta calculada
 * en cada venta.
 */
public class Producto {

    private String codigoBarras;
    private String nombre;
    private String categoria;
    private double precioUnitario;
    private double stockActual;
    private double stockMinimo;
    private boolean activo;

    public Producto() {
        this.codigoBarras = "";
        this.nombre = "";
        this.categoria = "General";
        this.precioUnitario = 0.0;
        this.stockActual = 0.0;
        this.stockMinimo = 5.0;
        this.activo = true;
    }

    public Producto(String codigoBarras, String nombre, String categoria,
            double precioUnitario, double stockActual, double stockMinimo, boolean activo) {
        this.codigoBarras = codigoBarras;
        this.nombre = nombre;
        this.categoria = categoria;
        this.precioUnitario = precioUnitario;
        this.stockActual = Math.round(stockActual * 10000.0) / 10000.0;
        this.stockMinimo = Math.round(stockMinimo * 10000.0) / 10000.0;
        this.activo = activo;
    }

    /**
     * Determina si el producto se comercializa al peso (por Kilo/Gramos),
     * en cuyo caso el Punto de Venta solicita el monto en pesos ($) que abonará el
     * cliente
     * y calcula matemáticamente la fracción de kilos/gramos a despachar y
     * descontar.
     */
    public boolean esProductoPesable() {
        if (this.categoria == null) {
            return false;
        }
        String catNorm = this.categoria.trim().toLowerCase();
        return catNorm.contains("kilo")
                || catNorm.contains("peso")
                || catNorm.contains("gramo")
                || catNorm.contains("carne")
                || catNorm.contains("carnicer")
                || catNorm.contains("fiambre")
                || catNorm.contains("fiambrer")
                || catNorm.contains("verdura")
                || catNorm.contains("fruta")
                || catNorm.contains("pan")
                || catNorm.contains("queso")
                || catNorm.contains("granel")
                || catNorm.contains("snacks");
    }

    /**
     * Alias de compatibilidad: todos los productos pesables operan bajo precio por
     * Kilo ($/Kg)
     * e infieren los kilos/gramos a partir del monto en pesos ingresado.
     */
    public boolean esVentaPorKilo() {
        return esProductoPesable();
    }

    public boolean esVentaPorPesoGramos() {
        return esProductoPesable();
    }

    public boolean tieneStockBajo() {
        return this.stockActual <= this.stockMinimo;
    }

    /**
     * Formatea el stock actual mostrando decimales si es un producto pesable (ej.
     * "9.750 Kg")
     * o un entero si es un producto por unidad (ej. "15 u.").
     */
    public String getStockFormateado() {
        if (esProductoPesable()) {
            return String.format("%.3f Kg", this.stockActual);
        }
        return String.format("%d u.", (int) Math.round(this.stockActual));
    }

    public String getCodigoBarras() {
        return codigoBarras;
    }

    public void setCodigoBarras(String codigoBarras) {
        this.codigoBarras = codigoBarras;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public String getCategoria() {
        return categoria;
    }

    public void setCategoria(String categoria) {
        this.categoria = categoria;
    }

    public double getPrecioUnitario() {
        return precioUnitario;
    }

    public void setPrecioUnitario(double precioUnitario) {
        this.precioUnitario = precioUnitario;
    }

    public double getStockActual() {
        return stockActual;
    }

    public void setStockActual(double stockActual) {
        this.stockActual = Math.round(stockActual * 10000.0) / 10000.0;
    }

    public double getStockMinimo() {
        return stockMinimo;
    }

    public void setStockMinimo(double stockMinimo) {
        this.stockMinimo = Math.round(stockMinimo * 10000.0) / 10000.0;
    }

    public boolean isActivo() {
        return activo;
    }

    public void setActivo(boolean activo) {
        this.activo = activo;
    }
}
