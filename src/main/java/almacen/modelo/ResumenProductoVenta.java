package almacen.modelo;

/**
 * Representa el resumen estadístico de rotación y rentabilidad de un producto
 * para los reportes de métricas de negocio.
 */
public class ResumenProductoVenta {

    private String codigoBarras;
    private String nombre;
    private String categoria;
    private double precioUnitario;
    private double stockActual;
    private int unidadesVendidas;
    private double montoTotalGenerado;
    private double costoTotalGenerado;
    private double gananciaNetaGenerada;

    public ResumenProductoVenta(String codigoBarras, String nombre, String categoria,
                                double precioUnitario, double stockActual,
                                int unidadesVendidas, double montoTotalGenerado) {
        this(codigoBarras, nombre, categoria, precioUnitario, stockActual,
                unidadesVendidas, montoTotalGenerado, 0.0, montoTotalGenerado);
    }

    public ResumenProductoVenta(String codigoBarras, String nombre, String categoria,
                                double precioUnitario, double stockActual,
                                int unidadesVendidas, double montoTotalGenerado,
                                double costoTotalGenerado, double gananciaNetaGenerada) {
        this.codigoBarras = codigoBarras;
        this.nombre = nombre;
        this.categoria = categoria;
        this.precioUnitario = precioUnitario;
        this.stockActual = stockActual;
        this.unidadesVendidas = unidadesVendidas;
        this.montoTotalGenerado = montoTotalGenerado;
        this.costoTotalGenerado = costoTotalGenerado;
        this.gananciaNetaGenerada = gananciaNetaGenerada;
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

    public double getPrecioUnitario() {
        return precioUnitario;
    }

    public double getStockActual() {
        return stockActual;
    }

    public int getUnidadesVendidas() {
        return unidadesVendidas;
    }

    public double getMontoTotalGenerado() {
        return montoTotalGenerado;
    }

    public double getCostoTotalGenerado() {
        return costoTotalGenerado;
    }

    public double getGananciaNetaGenerada() {
        return gananciaNetaGenerada;
    }
}
