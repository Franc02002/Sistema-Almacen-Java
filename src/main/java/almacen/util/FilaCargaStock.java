package almacen.util;

import java.math.BigDecimal;

/**
 * Representa un registro individual interpretado desde una planilla Excel (.xlsx o .csv)
 * tanto para la carga rápida de stock (formato clásico de 4 columnas) como para la
 * importación inicial completa del catálogo (8 columnas con costo, venta, stock mínimo y pesable).
 */
public class FilaCargaStock {

    public static final String ACCION_PENDIENTE = "PENDIENTE";
    public static final String ACCION_NUEVO = "NUEVO";
    public static final String ACCION_ACTUALIZAR = "ACTUALIZAR";
    public static final String ACCION_OMITIR = "OMITIR";
    public static final String ACCION_ERROR = "ERROR";

    private int numeroFila;
    private String codigoBarras;
    private String nombreProducto;
    private String categoria;
    private double cantidadASumar;
    private double nuevoPrecioOpcional;
    private String estadoValidacion;

    // Campos extendidos para importación inicial de catálogo (Fase 3)
    private final String nombreOriginalPlanilla;
    private final String categoriaOriginalPlanilla;
    private double precioCompra;
    private double precioVentaCalculado;
    private BigDecimal porcentajeObjetivoCalculado;
    private double stockMinimo;
    private Boolean esPesableExplicito;
    private boolean modoCatalogoCompleto;
    private boolean precioCalculadoAutomaticamente;
    private boolean validaParaImportar;
    private String tipoAccionPreview;

    public FilaCargaStock(int numeroFila, String codigoBarras, String nombreProducto,
                          String categoria, double cantidadASumar, double nuevoPrecioOpcional,
                          String estadoValidacion) {
        this(numeroFila, codigoBarras, nombreProducto, categoria,
                0.0, nuevoPrecioOpcional, cantidadASumar, 5.0, null, false, estadoValidacion);
    }

    public FilaCargaStock(int numeroFila, String codigoBarras, String nombreProducto,
                          String categoria, double precioCompra, double precioVentaPlanilla,
                          double stockActualOSumar, double stockMinimo, Boolean esPesableExplicito,
                          boolean modoCatalogoCompleto, String estadoValidacion) {
        this.numeroFila = numeroFila;
        this.codigoBarras = codigoBarras != null ? codigoBarras.trim() : "";
        this.nombreProducto = nombreProducto != null ? nombreProducto.trim() : "";
        this.categoria = categoria != null ? categoria.trim() : "";
        this.nombreOriginalPlanilla = this.nombreProducto;
        this.categoriaOriginalPlanilla = this.categoria;
        this.precioCompra = precioCompra;
        this.nuevoPrecioOpcional = precioVentaPlanilla;
        this.precioVentaCalculado = precioVentaPlanilla;
        this.cantidadASumar = stockActualOSumar;
        this.stockMinimo = stockMinimo >= 0 ? stockMinimo : 5.0;
        this.esPesableExplicito = esPesableExplicito;
        this.modoCatalogoCompleto = modoCatalogoCompleto;
        this.estadoValidacion = estadoValidacion != null ? estadoValidacion : ACCION_PENDIENTE;
        this.tipoAccionPreview = ACCION_PENDIENTE;
        this.validaParaImportar = false;
        this.precioCalculadoAutomaticamente = false;
        this.porcentajeObjetivoCalculado = null;
    }

    /**
     * Restaura los campos mutables derivados de la vista previa para poder re-evaluar
     * la misma lista en memoria si el usuario cambia el modo de importación o el % de recargo.
     */
    public void prepararReevaluacion() {
        this.nombreProducto = this.nombreOriginalPlanilla;
        this.categoria = this.categoriaOriginalPlanilla;
        this.precioVentaCalculado = this.nuevoPrecioOpcional;
        this.precioCalculadoAutomaticamente = false;
        this.porcentajeObjetivoCalculado = null;
        this.validaParaImportar = false;
        this.tipoAccionPreview = ACCION_PENDIENTE;
        this.estadoValidacion = ACCION_PENDIENTE;
    }

    public int getNumeroFila() {
        return numeroFila;
    }

    public String getCodigoBarras() {
        return codigoBarras;
    }

    public String getNombreProducto() {
        return nombreProducto;
    }

    public void setNombreProducto(String nombreProducto) {
        this.nombreProducto = nombreProducto;
    }

    public String getNombreOriginalPlanilla() {
        return nombreOriginalPlanilla;
    }

    public String getCategoria() {
        return categoria;
    }

    public void setCategoria(String categoria) {
        this.categoria = categoria;
    }

    public String getCategoriaOriginalPlanilla() {
        return categoriaOriginalPlanilla;
    }

    public double getCantidadASumar() {
        return cantidadASumar;
    }

    public double getNuevoPrecioOpcional() {
        return nuevoPrecioOpcional;
    }

    public double getPrecioCompra() {
        return precioCompra;
    }

    public double getPrecioVentaCalculado() {
        return precioVentaCalculado;
    }

    public void setPrecioVentaCalculado(double precioVentaCalculado) {
        this.precioVentaCalculado = precioVentaCalculado;
    }

    /**
     * Devuelve el precio de venta efectivo a aplicar: el calculado (si se activó el recargo
     * automático desde compra) o el que vino directamente en la planilla.
     */
    public double getPrecioVentaEfectivo() {
        return precioVentaCalculado > 0 ? precioVentaCalculado : nuevoPrecioOpcional;
    }

    public BigDecimal getPorcentajeObjetivoCalculado() {
        return porcentajeObjetivoCalculado;
    }

    public void setPorcentajeObjetivoCalculado(BigDecimal porcentajeObjetivoCalculado) {
        this.porcentajeObjetivoCalculado = porcentajeObjetivoCalculado;
    }

    public double getStockMinimo() {
        return stockMinimo;
    }

    public Boolean getEsPesableExplicito() {
        return esPesableExplicito;
    }

    public boolean isModoCatalogoCompleto() {
        return modoCatalogoCompleto;
    }

    public boolean isPrecioCalculadoAutomaticamente() {
        return precioCalculadoAutomaticamente;
    }

    public void setPrecioCalculadoAutomaticamente(boolean precioCalculadoAutomaticamente) {
        this.precioCalculadoAutomaticamente = precioCalculadoAutomaticamente;
    }

    public boolean isValidaParaImportar() {
        return validaParaImportar;
    }

    public void setValidaParaImportar(boolean validaParaImportar) {
        this.validaParaImportar = validaParaImportar;
    }

    public String getTipoAccionPreview() {
        return tipoAccionPreview;
    }

    public void setTipoAccionPreview(String tipoAccionPreview) {
        this.tipoAccionPreview = tipoAccionPreview;
    }

    public String getEstadoValidacion() {
        return estadoValidacion;
    }

    public void setEstadoValidacion(String estadoValidacion) {
        this.estadoValidacion = estadoValidacion;
    }
}
