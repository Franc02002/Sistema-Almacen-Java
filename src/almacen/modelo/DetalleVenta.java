package almacen.modelo;

/**
 * Representa un renglón (ítem) dentro de una Venta.
 * Soporta tanto productos vendidos por unidad como productos pesables donde el cajero
 * ingresa el monto total en pesos ($) que el cliente pagará y la capa Lógica infiere
 * matemáticamente la cantidad exacta de kilos y gramos vendidos:
 *   {@code kilosVendidos = montoIngresado / precioPorKilo}
 *   {@code gramosVendidos = Math.round(kilosVendidos * 1000)}
 * Incluye aplicación automática de reglas de descuento promocional sobre el subtotal:
 *   - Sección Higiene con 4 unidades o más: 8% de descuento.
 *   - Sección Galletitas con 3 unidades o más: 8% de descuento.
 */
public class DetalleVenta {

    private int idDetalle;
    private int idVenta;
    private String codigoBarras;
    private String nombreProducto;
    private String categoria;
    private int cantidad;
    private double kilosVendidos;
    private int gramosVendidos;
    private double precioUnitarioHistorico;
    private double porcentajeDescuento;
    private double montoDescuento;
    private double subtotal;

    public DetalleVenta() {
        this.idDetalle = 0;
        this.idVenta = 0;
        this.codigoBarras = "";
        this.nombreProducto = "";
        this.categoria = "";
        this.cantidad = 0;
        this.kilosVendidos = 0.0;
        this.gramosVendidos = 0;
        this.precioUnitarioHistorico = 0.0;
        this.porcentajeDescuento = 0.0;
        this.montoDescuento = 0.0;
        this.subtotal = 0.0;
    }

    /**
     * Constructor para productos estándar vendidos por unidad.
     */
    public DetalleVenta(String codigoBarras, String nombreProducto, int cantidad, double precioUnitarioHistorico) {
        this(codigoBarras, nombreProducto, "", cantidad, precioUnitarioHistorico);
    }

    /**
     * Constructor para productos vendidos por unidad con categoría para evaluación automática de descuentos.
     */
    public DetalleVenta(String codigoBarras, String nombreProducto, String categoria, int cantidad, double precioUnitarioHistorico) {
        this.idDetalle = 0;
        this.idVenta = 0;
        this.codigoBarras = codigoBarras;
        this.nombreProducto = nombreProducto;
        this.categoria = categoria != null ? categoria.trim() : "";
        this.cantidad = Math.max(0, cantidad);
        this.kilosVendidos = 0.0;
        this.gramosVendidos = 0;
        this.precioUnitarioHistorico = Math.max(0.0, precioUnitarioHistorico);
        this.porcentajeDescuento = 0.0;
        this.montoDescuento = 0.0;
        recalcularSubtotal();
    }

    /**
     * Fábrica para el nuevo flujo de Productos Pesables a partir del monto en pesos ($)
     * que el cliente abona y los kilos/gramos matemáticamente inferidos por la capa Lógica.
     *
     * @param codigoBarras      Código del producto pesable.
     * @param nombreBase        Nombre base del artículo.
     * @param montoPagadoPesos  Monto exacto en pesos ($) solicitado por el cliente (ej. $2500).
     * @param precioPorKilo     Precio por Kilo ($/Kg) configurado en la base de datos.
     * @param kilosInferidos    Cantidad exacta de Kilos inferida (montoPagadoPesos / precioPorKilo).
     * @param gramosInferidos   Cantidad equivalente en Gramos (redondeada al gramo).
     */
    public static DetalleVenta crearDetallePorMontoPesable(
            String codigoBarras,
            String nombreBase,
            double montoPagadoPesos,
            double precioPorKilo,
            double kilosInferidos,
            int gramosInferidos) {
        DetalleVenta d = new DetalleVenta();
        d.codigoBarras = codigoBarras;
        d.cantidad = 1;
        d.precioUnitarioHistorico = Math.max(0.0, Math.round(precioPorKilo * 100.0) / 100.0);
        d.kilosVendidos = Math.max(0.0, Math.round(kilosInferidos * 10000.0) / 10000.0);
        d.gramosVendidos = Math.max(0, gramosInferidos);
        d.porcentajeDescuento = 0.0;
        d.montoDescuento = 0.0;
        d.subtotal = Math.max(0.0, Math.round(montoPagadoPesos * 100.0) / 100.0);
        d.nombreProducto = String.format("%s (%.3f Kg / %d gr)", nombreBase, d.kilosVendidos, d.gramosVendidos);
        return d;
    }

    /**
     * Evalúa si el ítem cumple las condiciones exactas de descuento promocional:
     * - Sección Higiene y cantidad >= 4 unidades -> 8% de descuento.
     * - Sección Galletitas y cantidad >= 3 unidades -> 8% de descuento.
     */
    public boolean aplicaDescuentoPromocional() {
        if (esItemPorPeso() || this.categoria == null || this.cantidad <= 0) {
            return false;
        }
        String cat = this.categoria.trim();
        if ("Higiene".equalsIgnoreCase(cat) && this.cantidad >= 4) {
            return true;
        }
        if ("Galletitas".equalsIgnoreCase(cat) && this.cantidad >= 3) {
            return true;
        }
        return false;
    }

    public boolean tieneDescuentoAplicado() {
        return this.porcentajeDescuento > 0.0 && this.montoDescuento > 0.0;
    }

    /**
     * Recalcula el subtotal del renglón aplicando automáticamente los descuentos por sección y cantidad,
     * e incluyendo validaciones de seguridad para evitar precios o subtotales negativos.
     */
    public void recalcularSubtotal() {
        if (esItemPorPeso()) {
            this.porcentajeDescuento = 0.0;
            this.montoDescuento = 0.0;
            double precioSeguro = Math.max(0.0, this.precioUnitarioHistorico);
            if (this.subtotal <= 0.0 && this.kilosVendidos > 0.0) {
                double calc = this.kilosVendidos * precioSeguro;
                this.subtotal = Math.max(0.0, Math.round(calc * 100.0) / 100.0);
            } else if (this.subtotal <= 0.0 && this.gramosVendidos > 0) {
                double calc = (this.gramosVendidos / 1000.0) * precioSeguro;
                this.subtotal = Math.max(0.0, Math.round(calc * 100.0) / 100.0);
            }
        } else {
            if ((this.categoria == null || this.categoria.isEmpty()) && this.subtotal > 0.0 && this.idDetalle > 0) {
                return;
            }
            int cantSegura = Math.max(0, this.cantidad);
            double precioSeguro = Math.max(0.0, this.precioUnitarioHistorico);
            double subtotalBruto = cantSegura * precioSeguro;

            if (aplicaDescuentoPromocional()) {
                this.porcentajeDescuento = 8.0;
            } else {
                this.porcentajeDescuento = 0.0;
            }

            double pctSeguro = Math.max(0.0, Math.min(100.0, this.porcentajeDescuento));
            this.montoDescuento = Math.round((subtotalBruto * (pctSeguro / 100.0)) * 100.0) / 100.0;
            double subtotalNeto = Math.round((subtotalBruto - this.montoDescuento) * 100.0) / 100.0;
            this.subtotal = Math.max(0.0, subtotalNeto);
        }
    }

    public boolean esItemPorPeso() {
        return this.kilosVendidos > 0.0 || this.gramosVendidos > 0;
    }

    /**
     * Devuelve la cantidad exacta a descontar del inventario en la base de datos:
     * - Si es un producto pesable, devuelve la fracción exacta en Kilos ({@code kilosVendidos}).
     * - Si es un producto por unidad, devuelve {@code cantidad}.
     */
    public double getCantidadParaDescuentoStock() {
        if (this.kilosVendidos > 0.0) {
            return this.kilosVendidos;
        }
        if (this.gramosVendidos > 0) {
            return Math.round((this.gramosVendidos / 1000.0) * 10000.0) / 10000.0;
        }
        return this.cantidad;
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
        this.codigoBarras = codigoBarras;
    }

    public String getNombreProducto() {
        return nombreProducto;
    }

    public void setNombreProducto(String nombreProducto) {
        this.nombreProducto = nombreProducto;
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

    public double getKilosVendidos() {
        return kilosVendidos;
    }

    public void setKilosVendidos(double kilosVendidos) {
        this.kilosVendidos = Math.round(kilosVendidos * 10000.0) / 10000.0;
    }

    public int getGramosVendidos() {
        return gramosVendidos;
    }

    public void setGramosVendidos(int gramosVendidos) {
        this.gramosVendidos = gramosVendidos;
        if (this.kilosVendidos <= 0.0 && gramosVendidos > 0) {
            this.kilosVendidos = Math.round((gramosVendidos / 1000.0) * 10000.0) / 10000.0;
        }
    }

    public double getPrecioUnitarioHistorico() {
        return precioUnitarioHistorico;
    }

    public void setPrecioUnitarioHistorico(double precioUnitarioHistorico) {
        this.precioUnitarioHistorico = Math.max(0.0, precioUnitarioHistorico);
    }

    public double getPorcentajeDescuento() {
        return porcentajeDescuento;
    }

    public double getMontoDescuento() {
        return montoDescuento;
    }

    public double getSubtotal() {
        return subtotal;
    }

    public void setSubtotal(double subtotal) {
        this.subtotal = Math.max(0.0, Math.round(subtotal * 100.0) / 100.0);
    }
}
