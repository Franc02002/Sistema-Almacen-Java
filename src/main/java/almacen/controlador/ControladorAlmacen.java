package almacen.controlador;

import almacen.conexion.ConexionBD;
import almacen.dao.CajaTurnoDAO;
import almacen.dao.ClienteDeudorDAO;
import almacen.dao.ConfiguracionDAO;
import almacen.dao.MetricaDAO;
import almacen.dao.ProductoDAO;
import almacen.dao.UsuarioDAO;
import almacen.dao.VentaDAO;
import almacen.modelo.CajaTurno;
import almacen.modelo.ClienteDeudor;
import almacen.modelo.ConfiguracionNegocio;
import almacen.modelo.DetalleVenta;
import almacen.modelo.ModoAjustePrecio;
import almacen.modelo.ModoImportacionCatalogo;
import almacen.modelo.ModoRedondeoPrecio;
import almacen.modelo.MovimientoCaja;
import almacen.modelo.PagoDeuda;
import almacen.modelo.PagoVenta;
import almacen.modelo.Producto;
import almacen.modelo.PromocionCategoria;
import almacen.modelo.ResultadoCobroMP;
import almacen.modelo.ResumenArqueoCaja;
import almacen.modelo.ResumenMetricaDia;
import almacen.modelo.ResumenProductoVenta;
import almacen.modelo.Usuario;
import almacen.modelo.Venta;
import almacen.modelo.VistaPreviaAjustePrecio;
import almacen.servicio.ImpresionTicketService;
import almacen.servicio.MercadoPagoService;
import almacen.util.FilaCargaStock;
import almacen.util.LectorPlanillaExcel;
import almacen.util.MonedaUtil;
import almacen.util.RedondeoComercialUtil;
import java.awt.print.PrinterException;
import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Controlador central de la aplicación (Capa de Lógica de Negocio).
 * Opera con precisión decimal exacta ({@link BigDecimal}), modalidad explícita
 * de productos
 * pesables ({@code esPesable}) y transacciones atómicas en ventas, stock e
 * importaciones Excel.
 */
public class ControladorAlmacen {

    private static final Logger LOGGER = LoggerFactory.getLogger(ControladorAlmacen.class);

    private final ProductoDAO productoDAO;
    private final VentaDAO ventaDAO;
    private final ClienteDeudorDAO clienteDeudorDAO;
    private final MetricaDAO metricaDAO;
    private final ConfiguracionDAO configuracionDAO;
    private final UsuarioDAO usuarioDAO;
    private final CajaTurnoDAO cajaTurnoDAO;
    private final LectorPlanillaExcel lectorExcel;
    private final MercadoPagoService mercadoPagoService;
    private final ImpresionTicketService impresionTicketService;
    private ConfiguracionNegocio configuracionActual;
    private Usuario usuarioActual;
    private Venta ventaEnCurso;

    public ControladorAlmacen() {
        this.productoDAO = new ProductoDAO();
        this.ventaDAO = new VentaDAO();
        this.clienteDeudorDAO = new ClienteDeudorDAO();
        this.metricaDAO = new MetricaDAO();
        this.configuracionDAO = new ConfiguracionDAO();
        this.usuarioDAO = new UsuarioDAO();
        this.cajaTurnoDAO = new CajaTurnoDAO();
        this.lectorExcel = new LectorPlanillaExcel();
        this.mercadoPagoService = new MercadoPagoService();
        this.impresionTicketService = new ImpresionTicketService();
        this.configuracionActual = this.configuracionDAO.cargarConfiguracion();
        this.usuarioActual = null;
        this.ventaEnCurso = new Venta();
    }

    // =========================================================================
    // SECCIÓN 1: GESTIÓN DE PRODUCTOS Y CATÁLOGO
    // =========================================================================

    public List<Producto> obtenerCatalogoProductos() {
        return productoDAO.listarTodos();
    }

    public Producto buscarProductoPorCodigo(String codigoBarras) {
        if (codigoBarras == null || codigoBarras.trim().isEmpty()) {
            return null;
        }
        Producto p = productoDAO.buscarPorCodigoBarras(codigoBarras.trim());
        return (p != null && p.isActivo()) ? p : null;
    }

    public Producto buscarProductoPorCodigoIncluyendoBajas(String codigoBarras) {
        if (codigoBarras == null || codigoBarras.trim().isEmpty()) {
            return null;
        }
        return productoDAO.buscarPorCodigoBarras(codigoBarras.trim());
    }

    /**
     * Verifica si ya existe otro producto activo con exactamente el mismo nombre
     * bajo otro código de barras,
     * permitiendo a la interfaz prevenir o controlar duplicados con distinto
     * precio.
     */
    public Producto buscarConflictoNombreProducto(String nombre, String excluirCodigoBarras) {
        return productoDAO.buscarActivoPorNombreExacto(nombre, excluirCodigoBarras);
    }

    /**
     * Sobrecarga de compatibilidad que infiere {@code esPesable} por categoría en
     * altas nuevas
     * o preserva la modalidad explícita ya configurada si se mantiene la misma
     * categoría.
     */
    public String guardarProducto(String codigoBarras, String nombre, String categoria,
            double precioUnitario, double stockInicial, double stockMinimo) {
        String catNormalizada = (categoria == null || categoria.trim().isEmpty()) ? "Almacén" : categoria.trim();
        Producto existente = (codigoBarras != null && !codigoBarras.trim().isEmpty())
                ? productoDAO.buscarPorCodigoBarras(codigoBarras.trim())
                : null;
        boolean esPesable;
        if (existente != null && existente.getCategoria().equalsIgnoreCase(catNormalizada)) {
            esPesable = existente.esProductoPesable();
        } else {
            esPesable = Producto.inferirPesablePorCategoria(catNormalizada);
        }
        return guardarProducto(codigoBarras, nombre, catNormalizada, precioUnitario, stockInicial, stockMinimo,
                esPesable);
    }

    /**
     * Registra o actualiza un producto indicando explícitamente si se comercializa
     * por peso ($/Kg) o por unidad.
     */
    public String guardarProducto(String codigoBarras, String nombre, String categoria,
            double precioUnitario, double stockInicial, double stockMinimo,
            boolean esPesable) {
        Producto existente = (codigoBarras != null && !codigoBarras.trim().isEmpty())
                ? productoDAO.buscarPorCodigoBarras(codigoBarras.trim())
                : null;
        double costoPreservado = existente != null ? existente.getPrecioCosto() : 0.0;
        return guardarProducto(codigoBarras, nombre, categoria, precioUnitario, costoPreservado,
                stockInicial, stockMinimo, esPesable);
    }

    /**
     * Registra o actualiza un producto indicando precio de venta, precio de costo
     * y modalidad explícita ({@code esPesable}).
     */
    public String guardarProducto(String codigoBarras, String nombre, String categoria,
            double precioUnitario, double precioCosto, double stockInicial, double stockMinimo,
            boolean esPesable) {
        return guardarProducto(codigoBarras, nombre, categoria, precioUnitario, precioCosto,
                stockInicial, stockMinimo, esPesable, null);
    }

    /**
     * Registra o actualiza un producto. Si {@code porcentajeObjetivoPreservado} es
     * no nulo
     * (por ejemplo al aplicar un recálculo automático con redondeo al subir el
     * costo),
     * conserva ese porcentaje objetivo sin sobrescribirlo con el margen inflado por
     * el redondeo.
     * Si es {@code null} (alta o edición manual del precio de venta), recalcula el
     * objetivo
     * a partir de compra y venta.
     */
    public String guardarProducto(String codigoBarras, String nombre, String categoria,
            double precioUnitario, double precioCosto, double stockInicial, double stockMinimo,
            boolean esPesable, BigDecimal porcentajeObjetivoPreservado) {
        if (codigoBarras == null || codigoBarras.trim().isEmpty()) {
            return "ERROR: El código de barras es obligatorio.";
        }
        if (nombre == null || nombre.trim().isEmpty()) {
            return "ERROR: El nombre del producto es obligatorio.";
        }
        if (Double.isNaN(precioUnitario) || Double.isInfinite(precioUnitario) || precioUnitario <= 0) {
            return "ERROR: El precio de venta debe ser mayor a $0.00.";
        }
        if (Double.isNaN(precioCosto) || Double.isInfinite(precioCosto) || precioCosto < 0) {
            return "ERROR: El precio de costo no puede ser negativo.";
        }
        if (Double.isNaN(stockInicial) || Double.isInfinite(stockInicial) || stockInicial < 0) {
            return "ERROR: El stock no puede ser negativo.";
        }

        String codigoLimpio = codigoBarras.trim();
        String catLimpia = (categoria == null || categoria.trim().isEmpty()) ? "Almacén" : categoria.trim();
        BigDecimal precioDec = MonedaUtil.redondearMoneda(precioUnitario);
        BigDecimal costoDec = MonedaUtil.maximoCeroMoneda(MonedaUtil.redondearMoneda(precioCosto));
        BigDecimal stockDec = MonedaUtil.redondearPeso(stockInicial);
        BigDecimal minDec = MonedaUtil.maximoCeroPeso(MonedaUtil.redondearPeso(stockMinimo));

        if (precioDec.compareTo(BigDecimal.ZERO) <= 0) {
            return "ERROR: El precio de venta debe ser mayor a $0.00.";
        }

        Producto existente = productoDAO.buscarPorCodigoBarras(codigoLimpio);

        if (existente == null) {
            Producto nuevo = new Producto(
                    codigoLimpio,
                    nombre.trim(),
                    catLimpia,
                    precioDec,
                    costoDec,
                    stockDec,
                    minDec,
                    esPesable,
                    true);
            if (porcentajeObjetivoPreservado != null) {
                nuevo.setPorcentajeGananciaObjetivoDecimal(porcentajeObjetivoPreservado);
            } else {
                nuevo.recalcularPorcentajeGananciaObjetivoDesdePrecios();
            }
            boolean ok = productoDAO.insertarProducto(nuevo);
            if (ok) {
                return "OK: Producto '" + nuevo.getNombre() + "' registrado con éxito.";
            }
            return "ERROR: No se pudo guardar el producto en la base de datos.";
        } else {
            boolean estabaInactivo = !existente.isActivo();
            existente.setNombre(nombre.trim());
            existente.setCategoria(catLimpia);
            existente.setPrecioUnitarioDecimal(precioDec);
            existente.setPrecioCostoDecimal(costoDec);
            if (porcentajeObjetivoPreservado != null) {
                existente.setPorcentajeGananciaObjetivoDecimal(porcentajeObjetivoPreservado);
            } else {
                existente.recalcularPorcentajeGananciaObjetivoDesdePrecios();
            }
            existente.setStockActualDecimal(stockDec);
            existente.setStockMinimoDecimal(minDec);
            existente.setEsPesable(esPesable);
            existente.setActivo(true);
            boolean ok = productoDAO.actualizarProducto(existente);
            if (ok) {
                return estabaInactivo
                        ? "OK: Producto '" + existente.getNombre() + "' reactivado y actualizado correctamente."
                        : "OK: Datos del producto '" + existente.getNombre() + "' actualizados correctamente.";
            }
            return "ERROR: No se pudo actualizar el producto existente.";
        }
    }

    public ModoRedondeoPrecio getModoRedondeoDefecto() {
        return getConfiguracionNegocio().getModoRedondeoDefecto();
    }

    /**
     * Simula la actualización automática individual del precio de venta de un
     * producto
     * cuando cambia su precio de costo, aplicando el redondeo escalonado comercial
     * sin alterar el porcentaje de ganancia objetivo.
     */
    public VistaPreviaAjustePrecio simularAjusteIndividualPorCosto(String codigoBarras,
            double nuevoCosto,
            ModoRedondeoPrecio modoRedondeo) {
        Producto prod = buscarProductoPorCodigo(codigoBarras);
        if (prod == null || Double.isNaN(nuevoCosto) || Double.isInfinite(nuevoCosto) || nuevoCosto <= 0.0) {
            return null;
        }
        ModoRedondeoPrecio modoEfectivo = modoRedondeo != null ? modoRedondeo : getModoRedondeoDefecto();
        return VistaPreviaAjustePrecio.simular(
                prod,
                MonedaUtil.redondearMoneda(nuevoCosto),
                ModoAjustePrecio.MANTENER_MARGEN_NUEVO_COSTO,
                modoEfectivo);
    }

    public BigDecimal calcularPrecioVentaPorMargen(double precioCosto, double porcentajeRecargo) {
        if (Double.isNaN(precioCosto) || Double.isInfinite(precioCosto) || precioCosto <= 0
                || Double.isNaN(porcentajeRecargo) || Double.isInfinite(porcentajeRecargo)) {
            return MonedaUtil.CERO_MONEDA;
        }
        return Producto.calcularPrecioVentaDesdeCostoYMargen(
                MonedaUtil.redondearMoneda(precioCosto),
                MonedaUtil.redondearMoneda(porcentajeRecargo));
    }

    /**
     * Elimina (da de baja lógica) un producto de forma robusta:
     * exige rol ADMIN o ENCARGADO, motivo obligatorio, bloquea si está cargado en
     * el carrito actual,
     * preserva intacto el historial de tickets/métricas y registra auditoría en
     * {@code MOVIMIENTO_STOCK}.
     */
    public String eliminarProducto(String codigoBarras, String motivo) {
        if (usuarioActual != null && !usuarioActual.puedeGestionarProductos()) {
            return "ERROR: Solo los roles ADMIN o ENCARGADO tienen permiso para eliminar productos.";
        }
        if (codigoBarras == null || codigoBarras.trim().isEmpty()) {
            return "ERROR: Seleccione un producto válido para eliminar.";
        }
        if (motivo == null || motivo.trim().length() < 3) {
            return "ERROR: Debe ingresar un motivo de eliminación (mínimo 3 caracteres).";
        }

        String codigoLimpio = codigoBarras.trim();
        Producto prod = productoDAO.buscarPorCodigoBarras(codigoLimpio);
        if (prod == null || !prod.isActivo()) {
            return "ERROR: El producto con código [" + codigoLimpio + "] no existe o ya fue eliminado.";
        }

        // Proteger coherencia del punto de venta si el artículo está en el carrito
        // actual
        List<DetalleVenta> enCarrito = ventaEnCurso.getDetalles();
        for (int i = 0; i < enCarrito.size(); i++) {
            if (codigoLimpio.equals(enCarrito.get(i).getCodigoBarras())) {
                return "ERROR: No se puede eliminar '" + prod.getNombre()
                        + "' porque se encuentra cargado en la venta en curso. Quítelo del carrito primero.";
            }
        }

        String autor = usuarioActual != null ? usuarioActual.getUsername() : "admin";
        boolean ok = productoDAO.darDeBajaProductoTransaccional(codigoLimpio, motivo.trim(), autor);
        if (ok) {
            return "OK: Producto '" + prod.getNombre() + "' [" + codigoLimpio
                    + "] eliminado del catálogo (se conserva su historial de ventas).";
        }
        return "ERROR: No se pudo eliminar el producto en la base de datos.";
    }

    public String actualizarPreciosPorCategoria(String categoria, double porcentaje, boolean aumentar) {
        if (categoria == null || categoria.trim().isEmpty()) {
            return "ERROR: Debe seleccionar una categoría válida.";
        }
        if (Double.isNaN(porcentaje) || Double.isInfinite(porcentaje) || porcentaje <= 0.0) {
            return "ERROR: El porcentaje debe ser un valor numérico mayor a 0%.";
        }
        if (!aumentar && porcentaje >= 100.0) {
            return "ERROR: El porcentaje de disminución debe ser menor al 100% para evitar precios cero o negativos.";
        }

        int actualizados = productoDAO.actualizarPreciosPorCategoria(categoria.trim(), porcentaje, aumentar);
        if (actualizados < 0) {
            return "ERROR: La operación fue rechazada porque generaría precios inválidos o negativos.";
        }
        if (actualizados == 0) {
            return "AVISO: No hay productos registrados en la categoría '" + categoria.trim() + "' para actualizar.";
        }

        String operacion = aumentar ? "aumentaron" : "disminuyeron";
        return String.format("OK: Se %s un %.2f%% los precios de %d producto(s) de la categoría '%s'.",
                operacion, porcentaje, actualizados, categoria.trim());
    }

    /**
     * Aplica masivamente un ajuste por monto fijo (+$, -$ o precio fijo =$) sobre
     * los productos seleccionados
     * (por ejemplo, todas las variedades/sabores de una misma línea como "Manaos
     * 3L").
     */
    public String actualizarPreciosMontoFijoEnLote(List<String> codigosBarras, double monto, ModoAjustePrecio modo) {
        return aplicarAjustePreciosEnLote(codigosBarras, monto, modo);
    }

    /**
     * Genera la vista previa "Antes -> Después" para una lista de códigos de barras
     * bajo cualquiera de los modos de {@link ModoAjustePrecio}.
     */
    public List<VistaPreviaAjustePrecio> previsualizarAjustePreciosEnLote(
            List<String> codigosBarras, double valor, ModoAjustePrecio modo) {
        return previsualizarAjustePreciosEnLote(codigosBarras, valor, modo, getModoRedondeoDefecto());
    }

    public List<VistaPreviaAjustePrecio> previsualizarAjustePreciosEnLote(
            List<String> codigosBarras, double valor, ModoAjustePrecio modo, ModoRedondeoPrecio modoRedondeo) {
        List<VistaPreviaAjustePrecio> preview = new ArrayList<>();
        if (codigosBarras == null || codigosBarras.isEmpty() || modo == null
                || Double.isNaN(valor) || Double.isInfinite(valor)) {
            return preview;
        }
        ModoRedondeoPrecio redondeoActivo = modoRedondeo != null ? modoRedondeo : getModoRedondeoDefecto();
        BigDecimal valorDec = MonedaUtil.redondearMoneda(valor);
        for (int i = 0; i < codigosBarras.size(); i++) {
            String cod = codigosBarras.get(i);
            Producto p = buscarProductoPorCodigo(cod);
            if (p != null) {
                preview.add(VistaPreviaAjustePrecio.simular(p, valorDec, modo, redondeoActivo));
            }
        }
        return preview;
    }

    public String aplicarAjustePreciosEnLote(List<String> codigosBarras, double valor, ModoAjustePrecio modo) {
        return aplicarAjustePreciosEnLote(codigosBarras, valor, modo, getModoRedondeoDefecto());
    }

    public String aplicarAjustePreciosEnLote(List<String> codigosBarras, double valor,
            ModoAjustePrecio modo, ModoRedondeoPrecio modoRedondeo) {
        if (codigosBarras == null || codigosBarras.isEmpty()) {
            return "ERROR: Debe seleccionar al menos un producto para aplicar el ajuste.";
        }
        if (modo == null) {
            return "ERROR: Seleccione un modo de ajuste válido.";
        }
        if (Double.isNaN(valor) || Double.isInfinite(valor)) {
            return "ERROR: El valor ingresado no es válido.";
        }
        if (modo != ModoAjustePrecio.MANTENER_MARGEN_PORCENTAJE_COSTO && valor <= 0.0) {
            return "ERROR: El monto ingresado debe ser mayor a $0.00.";
        }
        if (modo == ModoAjustePrecio.MANTENER_MARGEN_PORCENTAJE_COSTO && valor == 0.0) {
            return "ERROR: El porcentaje ingresado debe ser distinto de 0%.";
        }

        ModoRedondeoPrecio redondeoActivo = modoRedondeo != null ? modoRedondeo : getModoRedondeoDefecto();
        int actualizados = productoDAO.actualizarPreciosYCostosEnLote(codigosBarras, valor, modo, redondeoActivo);
        if (actualizados < 0) {
            if (modo == ModoAjustePrecio.MANTENER_MARGEN_NUEVO_COSTO) {
                return "ERROR: Operación cancelada. Algún producto seleccionado no tiene Precio de Compra base cargado o generaría un precio inválido.";
            }
            return "ERROR: Operación cancelada porque al menos un producto quedaría con precio $0.00 o negativo.";
        }
        if (actualizados == 0) {
            return "AVISO: No se encontraron productos activos para actualizar.";
        }

        String accionTxt;
        if (modo == ModoAjustePrecio.MANTENER_MARGEN_NUEVO_COSTO) {
            accionTxt = String.format("actualizó el costo a $ %.2f manteniendo el %% de recargo en",
                    Double.valueOf(valor));
        } else if (modo == ModoAjustePrecio.MANTENER_MARGEN_PORCENTAJE_COSTO) {
            accionTxt = String.format("aplicó un %+.2f%% manteniendo el margen en", Double.valueOf(valor));
        } else if (modo == ModoAjustePrecio.SUMAR_MONTO) {
            accionTxt = String.format("sumaron +$ %.2f a la venta de", Double.valueOf(valor));
        } else if (modo == ModoAjustePrecio.RESTAR_MONTO) {
            accionTxt = String.format("descontaron -$ %.2f a la venta de", Double.valueOf(valor));
        } else {
            accionTxt = String.format("fijó el precio de venta en $ %.2f para", Double.valueOf(valor));
        }
        return String.format("OK: Se %s %d producto(s) seleccionado(s).", accionTxt, Integer.valueOf(actualizados));
    }

    // =========================================================================
    // SECCIÓN 2: CARGA DE STOCK MANUAL Y POR PLANILLA EXCEL (TRANSACCIONAL)
    // =========================================================================

    public String cargarStockManual(String codigoBarras, double cantidadASumar, String observacion) {
        if (codigoBarras == null || codigoBarras.trim().isEmpty()) {
            return "ERROR: Debe escanear o escribir un código de barras.";
        }
        if (Double.isNaN(cantidadASumar) || Double.isInfinite(cantidadASumar) || cantidadASumar <= 0) {
            return "ERROR: La cantidad de stock a sumar debe ser mayor a cero.";
        }

        BigDecimal cantDecimal = MonedaUtil.redondearPeso(cantidadASumar);
        if (cantDecimal.compareTo(BigDecimal.ZERO) <= 0) {
            return "ERROR: La cantidad de stock a sumar debe ser mayor a cero.";
        }

        Producto p = productoDAO.buscarPorCodigoBarras(codigoBarras.trim());
        if (p == null || !p.isActivo()) {
            return "ERROR: No existe ningún producto activo con el código de barras '" + codigoBarras.trim() + "'.";
        }

        String nota = (observacion == null || observacion.trim().isEmpty())
                ? "Ingreso manual por mostrador"
                : observacion.trim();
        boolean exito = productoDAO.sumarStock(p.getCodigoBarras(), cantDecimal.doubleValue(), "MANUAL", nota);
        if (exito) {
            BigDecimal nuevoStock = p.getStockActualDecimal().add(cantDecimal);
            String unidad = p.esProductoPesable() ? "Kg" : "u.";
            return String.format("OK: Se sumaron %.3f %s a '%s'. Stock resultante: %.3f %s.",
                    cantDecimal.doubleValue(), unidad, p.getNombre(), nuevoStock.doubleValue(), unidad);
        }
        return "ERROR: Falló la actualización del stock en la base de datos.";
    }

    public void generarPlantillaCatalogoCsv(File archivoDestino) throws IOException {
        lectorExcel.generarPlantillaCatalogoCsv(archivoDestino);
    }

    public List<FilaCargaStock> previsualizarPlanillaExcel(File archivoExcel) throws IOException {
        return previsualizarImportacionCatalogo(
                archivoExcel,
                ModoImportacionCatalogo.CREAR_Y_SUMAR_STOCK,
                false,
                0.0,
                getModoRedondeoDefecto());
    }

    /**
     * Lee una planilla (.xlsx o .csv) y evalúa fila por fila qué acción se
     * ejecutará
     * según el {@link ModoImportacionCatalogo} elegido y la regla opcional de
     * cálculo
     * automático de precio de venta desde costo + % de ganancia con redondeo
     * comercial.
     */
    public List<FilaCargaStock> previsualizarImportacionCatalogo(
            File archivoExcel,
            ModoImportacionCatalogo modo,
            boolean calcularVentaDesdeCompra,
            double porcentajeGananciaDefecto,
            ModoRedondeoPrecio modoRedondeo) throws IOException {
        List<FilaCargaStock> filas = lectorExcel.interpretarArchivo(archivoExcel);
        return evaluarPrevisualizacionImportacion(
                filas, modo, calcularVentaDesdeCompra, porcentajeGananciaDefecto, modoRedondeo);
    }

    /**
     * Re-evalúa en memoria una lista ya interpretada de {@link FilaCargaStock} sin
     * volver
     * a leer el archivo de disco (útil al cambiar modo de importación, % o redondeo
     * en la UI).
     */
    public List<FilaCargaStock> evaluarPrevisualizacionImportacion(
            List<FilaCargaStock> filas,
            ModoImportacionCatalogo modo,
            boolean calcularVentaDesdeCompra,
            double porcentajeGananciaDefecto,
            ModoRedondeoPrecio modoRedondeo) {
        if (filas == null) {
            return new ArrayList<>();
        }
        ModoImportacionCatalogo modoActivo = modo != null ? modo : ModoImportacionCatalogo.CREAR_Y_SUMAR_STOCK;
        ModoRedondeoPrecio redondeoActivo = modoRedondeo != null ? modoRedondeo : getModoRedondeoDefecto();
        boolean porcentajeValido = calcularVentaDesdeCompra
                && !Double.isNaN(porcentajeGananciaDefecto)
                && !Double.isInfinite(porcentajeGananciaDefecto)
                && porcentajeGananciaDefecto >= 0.0;
        BigDecimal pctDefectoDec = porcentajeValido ? MonedaUtil.redondearMoneda(porcentajeGananciaDefecto) : null;

        Map<String, Integer> primeraAparicionPorCodigo = new HashMap<>();
        Map<String, Double> precioVistoPorCodigo = new HashMap<>();

        for (int i = 0; i < filas.size(); i++) {
            FilaCargaStock fila = filas.get(i);
            fila.prepararReevaluacion();

            String cod = fila.getCodigoBarras();
            if (cod == null || cod.trim().isEmpty()) {
                fila.setTipoAccionPreview(FilaCargaStock.ACCION_ERROR);
                fila.setValidaParaImportar(false);
                fila.setEstadoValidacion("ERROR: Código de barras vacío");
                continue;
            }
            if (fila.getCantidadASumar() < 0) {
                fila.setTipoAccionPreview(FilaCargaStock.ACCION_ERROR);
                fila.setValidaParaImportar(false);
                fila.setEstadoValidacion("ERROR: Stock negativo (" + fila.getCantidadASumar() + ")");
                continue;
            }

            // Resolver precio de venta efectivo (directo de la planilla o calculado desde
            // compra + % + redondeo)
            String sufijoCalculoPrecio = "";
            if (fila.getNuevoPrecioOpcional() > 0) {
                fila.setPrecioVentaCalculado(MonedaUtil.redondearMoneda(fila.getNuevoPrecioOpcional()).doubleValue());
                fila.setPrecioCalculadoAutomaticamente(false);
                fila.setPorcentajeObjetivoCalculado(null);
            } else if (porcentajeValido && fila.getPrecioCompra() > 0) {
                BigDecimal costoDec = MonedaUtil.redondearMoneda(fila.getPrecioCompra());
                BigDecimal bruto = RedondeoComercialUtil.calcularPrecioBruto(costoDec, pctDefectoDec);
                BigDecimal ventaRedondeada = RedondeoComercialUtil.redondearPrecioComercial(
                        bruto, costoDec, redondeoActivo);
                fila.setPrecioVentaCalculado(ventaRedondeada.doubleValue());
                fila.setPrecioCalculadoAutomaticamente(true);
                fila.setPorcentajeObjetivoCalculado(pctDefectoDec);
                sufijoCalculoPrecio = String.format(" [Venta calc. +%s%% -> $ %.2f (%s)]",
                        pctDefectoDec.stripTrailingZeros().toPlainString(),
                        Double.valueOf(ventaRedondeada.doubleValue()),
                        redondeoActivo.getEtiqueta());
            } else {
                fila.setPrecioVentaCalculado(0.0);
                fila.setPrecioCalculadoAutomaticamente(false);
                fila.setPorcentajeObjetivoCalculado(null);
            }

            double precioVentaEfectivo = fila.getPrecioVentaEfectivo();
            boolean repetidoEnArchivo = primeraAparicionPorCodigo.containsKey(cod);
            String avisoRepetido = "";
            if (repetidoEnArchivo) {
                int filaPrev = primeraAparicionPorCodigo.get(cod).intValue();
                double precioPrev = precioVistoPorCodigo.getOrDefault(cod, Double.valueOf(0.0)).doubleValue();
                if (modoActivo == ModoImportacionCatalogo.SOLO_NUEVOS) {
                    avisoRepetido = " [Código duplicado de fila " + filaPrev + "]";
                } else if (modoActivo == ModoImportacionCatalogo.CREAR_Y_REEMPLAZAR) {
                    avisoRepetido = " [AVISO: Sobrescribe lo indicado en fila " + filaPrev + "]";
                } else if (precioVentaEfectivo > 0 && precioPrev > 0
                        && Math.abs(precioVentaEfectivo - precioPrev) > 0.009) {
                    avisoRepetido = " [AVISO: Código repetido de fila " + filaPrev + " con distinto precio]";
                } else {
                    avisoRepetido = " [Código repetido de fila " + filaPrev + ": acumula stock]";
                }
            } else {
                primeraAparicionPorCodigo.put(cod, Integer.valueOf(fila.getNumeroFila()));
            }
            if (precioVentaEfectivo > 0) {
                precioVistoPorCodigo.put(cod, Double.valueOf(precioVentaEfectivo));
            }

            Producto p = productoDAO.buscarPorCodigoBarras(cod);
            boolean existeActivo = (p != null && p.isActivo());

            if (existeActivo) {
                if (fila.getNombreOriginalPlanilla().isEmpty()
                        || modoActivo != ModoImportacionCatalogo.CREAR_Y_REEMPLAZAR) {
                    fila.setNombreProducto(p.getNombre());
                }
                if (fila.getCategoriaOriginalPlanilla().isEmpty()) {
                    fila.setCategoria(p.getCategoria());
                }

                if (modoActivo == ModoImportacionCatalogo.SOLO_NUEVOS) {
                    fila.setTipoAccionPreview(FilaCargaStock.ACCION_OMITIR);
                    fila.setValidaParaImportar(false);
                    fila.setEstadoValidacion("OMITIDO (Ya existe en catálogo: " + p.getNombre() + ")" + avisoRepetido);
                } else if (modoActivo == ModoImportacionCatalogo.CREAR_Y_REEMPLAZAR) {
                    BigDecimal stockNuevo = MonedaUtil.redondearPeso(fila.getCantidadASumar())
                            .setScale(3, RoundingMode.HALF_UP);
                    fila.setTipoAccionPreview(FilaCargaStock.ACCION_ACTUALIZAR);
                    fila.setValidaParaImportar(true);
                    fila.setEstadoValidacion("REEMPLAZAR (Stock: " + p.getStockFormateado()
                            + " -> " + stockNuevo.toPlainString() + ")" + sufijoCalculoPrecio + avisoRepetido);
                } else {
                    BigDecimal cantSumar = MonedaUtil.redondearPeso(fila.getCantidadASumar());
                    boolean tieneCambioPrecio = precioVentaEfectivo > 0 || fila.getPrecioCompra() > 0;
                    if (cantSumar.compareTo(BigDecimal.ZERO) <= 0 && !tieneCambioPrecio) {
                        fila.setTipoAccionPreview(FilaCargaStock.ACCION_OMITIR);
                        fila.setValidaParaImportar(false);
                        fila.setEstadoValidacion("OMITIDO (Sin stock ni precios para actualizar)" + avisoRepetido);
                    } else {
                        BigDecimal nuevo = p.getStockActualDecimal()
                                .add(cantSumar)
                                .setScale(3, RoundingMode.HALF_UP);
                        fila.setTipoAccionPreview(FilaCargaStock.ACCION_ACTUALIZAR);
                        fila.setValidaParaImportar(true);
                        fila.setEstadoValidacion("LISTO (Stock actual: " + p.getStockFormateado()
                                + " -> Nuevo: " + nuevo.toPlainString() + ")" + sufijoCalculoPrecio + avisoRepetido);
                    }
                }
            } else {
                // Producto nuevo (o inactivo dado de baja que se reactivará)
                if (repetidoEnArchivo && modoActivo == ModoImportacionCatalogo.SOLO_NUEVOS) {
                    fila.setTipoAccionPreview(FilaCargaStock.ACCION_OMITIR);
                    fila.setValidaParaImportar(false);
                    fila.setEstadoValidacion("OMITIDO (Código duplicado en fila "
                            + primeraAparicionPorCodigo.get(cod) + ")");
                    continue;
                }

                boolean tieneNombre = fila.getNombreOriginalPlanilla() != null
                        && !fila.getNombreOriginalPlanilla().trim().isEmpty();
                boolean tienePrecioVenta = precioVentaEfectivo > 0;
                boolean cantidadOkLegacy = fila.isModoCatalogoCompleto() || fila.getCantidadASumar() > 0;

                if (tieneNombre && tienePrecioVenta && cantidadOkLegacy) {
                    fila.setTipoAccionPreview(FilaCargaStock.ACCION_NUEVO);
                    fila.setValidaParaImportar(true);
                    String etiquetaReactivar = (p != null && !p.isActivo()) ? " (Reactivar)" : "";
                    fila.setEstadoValidacion("NUEVO PRODUCTO A CREAR" + etiquetaReactivar
                            + sufijoCalculoPrecio + avisoRepetido);
                } else {
                    fila.setTipoAccionPreview(FilaCargaStock.ACCION_ERROR);
                    fila.setValidaParaImportar(false);
                    if (!tieneNombre && !tienePrecioVenta) {
                        fila.setEstadoValidacion(
                                "ERROR: Código no registrado (falta nombre y precio de venta)" + avisoRepetido);
                    } else if (!tieneNombre) {
                        fila.setEstadoValidacion("ERROR: Falta nombre del producto para crear el alta" + avisoRepetido);
                    } else if (!tienePrecioVenta) {
                        if (fila.getPrecioCompra() > 0) {
                            fila.setEstadoValidacion(
                                    "ERROR: Falta precio de venta (active cálculo desde compra o complete precio_venta)"
                                            + avisoRepetido);
                        } else {
                            fila.setEstadoValidacion("ERROR: Falta precio de venta (> $0)" + avisoRepetido);
                        }
                    } else {
                        fila.setEstadoValidacion("CÓDIGO NO REGISTRADO EN ALMACÉN" + avisoRepetido);
                    }
                }
            }
        }
        return filas;
    }

    /**
     * Aplica toda la planilla Excel dentro de una única transacción SQL atómica
     * (ACID) en modo clásico (crear nuevos y sumar stock a existentes).
     */
    public int aplicarCargaDesdeExcel(List<FilaCargaStock> filas, String nombreArchivo) {
        return aplicarImportacionCatalogo(filas, nombreArchivo, ModoImportacionCatalogo.CREAR_Y_SUMAR_STOCK);
    }

    /**
     * Aplica la importación masiva de catálogo/stock dentro de una única transacción SQL ACID
     * respetando el {@link ModoImportacionCatalogo} elegido. Si ocurre cualquier fallo SQL a mitad
     * del lote, revierte toda la operación para evitar cargas parciales.
     */
    public int aplicarImportacionCatalogo(List<FilaCargaStock> filas, String nombreArchivo,
            ModoImportacionCatalogo modo) {
        if (filas == null || filas.isEmpty()) {
            return 0;
        }
        ModoImportacionCatalogo modoActivo = modo != null ? modo : ModoImportacionCatalogo.CREAR_Y_SUMAR_STOCK;

        Connection conn = null;
        List<String> estadosPrevios = new ArrayList<>(filas.size());
        for (int i = 0; i < filas.size(); i++) {
            estadosPrevios.add(filas.get(i).getEstadoValidacion());
        }

        try {
            conn = ConexionBD.obtenerConexion();
            conn.setAutoCommit(false);

            int procesados = 0;
            for (int i = 0; i < filas.size(); i++) {
                FilaCargaStock fila = filas.get(i);
                if (fila.getCodigoBarras() == null || fila.getCodigoBarras().trim().isEmpty()) {
                    continue;
                }
                if (fila.getCantidadASumar() < 0) {
                    continue;
                }
                if (FilaCargaStock.ACCION_ERROR.equals(fila.getTipoAccionPreview())
                        || FilaCargaStock.ACCION_OMITIR.equals(fila.getTipoAccionPreview())) {
                    continue;
                }

                BigDecimal cantPlanilla = MonedaUtil.redondearPeso(fila.getCantidadASumar());
                double precioVentaEf = fila.getPrecioVentaEfectivo();
                double precioCompraEf = fila.getPrecioCompra();

                Producto existente = productoDAO.buscarPorCodigoBarrasEnConexion(conn, fila.getCodigoBarras());
                String obs = "Importado desde " + nombreArchivo + " (Fila " + fila.getNumeroFila() + ")";

                if (existente != null && existente.isActivo()) {
                    if (modoActivo == ModoImportacionCatalogo.SOLO_NUEVOS) {
                        fila.setEstadoValidacion("OMITIDO (Ya existía)");
                        continue;
                    }

                    if (modoActivo == ModoImportacionCatalogo.CREAR_Y_REEMPLAZAR) {
                        BigDecimal stockAnterior = existente.getStockActualDecimal();
                        if (fila.getNombreOriginalPlanilla() != null && !fila.getNombreOriginalPlanilla().isEmpty()) {
                            existente.setNombre(fila.getNombreOriginalPlanilla());
                        }
                        if (fila.getCategoriaOriginalPlanilla() != null && !fila.getCategoriaOriginalPlanilla().isEmpty()) {
                            existente.setCategoria(fila.getCategoriaOriginalPlanilla());
                        }
                        if (precioCompraEf > 0) {
                            existente.setPrecioCostoDecimal(MonedaUtil.redondearMoneda(precioCompraEf));
                        }
                        if (precioVentaEf > 0) {
                            existente.setPrecioUnitarioDecimal(MonedaUtil.redondearMoneda(precioVentaEf));
                            existente.setPorcentajeGananciaObjetivoDecimal(fila.getPorcentajeObjetivoCalculado());
                        }
                        if (fila.isModoCatalogoCompleto()) {
                            existente.setStockMinimoDecimal(MonedaUtil.redondearPeso(fila.getStockMinimo()));
                        }
                        if (fila.getEsPesableExplicito() != null) {
                            existente.setEsPesable(fila.getEsPesableExplicito().booleanValue());
                        }
                        existente.setStockActualDecimal(cantPlanilla);

                        if (!productoDAO.actualizarProductoEnConexion(conn, existente)) {
                            throw new SQLException("No se pudo reemplazar producto en fila " + fila.getNumeroFila());
                        }
                        BigDecimal diffStock = cantPlanilla.subtract(stockAnterior);
                        if (diffStock.compareTo(BigDecimal.ZERO) != 0) {
                            productoDAO.registrarMovimientoStockEnConexion(
                                    conn, existente.getCodigoBarras(), diffStock, "IMPORTACION_REEMPLAZO", obs);
                        }
                        fila.setEstadoValidacion("REEMPLAZADO (Stock: " + cantPlanilla.stripTrailingZeros().toPlainString() + ")");
                        procesados++;
                    } else {
                        // CREAR_Y_SUMAR_STOCK
                        boolean actualizadoDatos = false;
                        if (precioCompraEf > 0) {
                            existente.setPrecioCostoDecimal(MonedaUtil.redondearMoneda(precioCompraEf));
                            actualizadoDatos = true;
                        }
                        if (precioVentaEf > 0) {
                            existente.setPrecioUnitarioDecimal(MonedaUtil.redondearMoneda(precioVentaEf));
                            if (fila.getPorcentajeObjetivoCalculado() != null) {
                                existente.setPorcentajeGananciaObjetivoDecimal(fila.getPorcentajeObjetivoCalculado());
                            } else if (precioCompraEf > 0) {
                                existente.setPorcentajeGananciaObjetivoDecimal(null);
                            }
                            actualizadoDatos = true;
                        }
                        if (actualizadoDatos) {
                            if (!productoDAO.actualizarProductoEnConexion(conn, existente)) {
                                throw new SQLException("No se pudo actualizar precios en fila " + fila.getNumeroFila());
                            }
                        }

                        if (cantPlanilla.compareTo(BigDecimal.ZERO) > 0) {
                            boolean ok = productoDAO.sumarStockEnConexion(
                                    conn,
                                    existente.getCodigoBarras(),
                                    cantPlanilla,
                                    "PLANILLA_EXCEL",
                                    obs);
                            if (!ok) {
                                throw new SQLException("No se pudo sumar stock en fila " + fila.getNumeroFila());
                            }
                            fila.setEstadoValidacion("CARGADO (+ " + cantPlanilla.stripTrailingZeros().toPlainString() + ")");
                            procesados++;
                        } else if (actualizadoDatos) {
                            fila.setEstadoValidacion("PRECIOS ACTUALIZADOS");
                            procesados++;
                        }
                    }
                } else {
                    // Producto nuevo o inactivo (reactivar)
                    String nombreAlta = fila.getNombreOriginalPlanilla();
                    boolean cantidadOk = fila.isModoCatalogoCompleto() || cantPlanilla.compareTo(BigDecimal.ZERO) > 0;
                    if (nombreAlta == null || nombreAlta.isEmpty() || precioVentaEf <= 0 || !cantidadOk) {
                        continue;
                    }
                    String cat = (fila.getCategoriaOriginalPlanilla() != null
                            && !fila.getCategoriaOriginalPlanilla().isEmpty())
                            ? fila.getCategoriaOriginalPlanilla()
                            : "Almacén";
                    boolean esPesable = fila.getEsPesableExplicito() != null
                            ? fila.getEsPesableExplicito().booleanValue()
                            : Producto.inferirPesablePorCategoria(cat);
                    BigDecimal costoNuevo = precioCompraEf > 0
                            ? MonedaUtil.redondearMoneda(precioCompraEf)
                            : MonedaUtil.CERO_MONEDA;
                    BigDecimal ventaNueva = MonedaUtil.redondearMoneda(precioVentaEf);
                    BigDecimal stockMinNuevo = MonedaUtil.redondearPeso(fila.getStockMinimo());

                    Producto nuevo = new Producto(
                            fila.getCodigoBarras(),
                            nombreAlta,
                            cat,
                            ventaNueva,
                            costoNuevo,
                            fila.getPorcentajeObjetivoCalculado(),
                            MonedaUtil.CERO_PESO,
                            stockMinNuevo,
                            esPesable,
                            true);

                    boolean guardado;
                    if (existente != null && !existente.isActivo()) {
                        guardado = productoDAO.actualizarProductoEnConexion(conn, nuevo);
                    } else {
                        guardado = productoDAO.insertarProductoEnConexion(conn, nuevo);
                    }
                    if (!guardado) {
                        throw new SQLException("No se pudo crear producto nuevo en fila " + fila.getNumeroFila());
                    }

                    if (cantPlanilla.compareTo(BigDecimal.ZERO) > 0) {
                        String origenStock = fila.isModoCatalogoCompleto() ? "IMPORTACION_CATALOGO" : "PLANILLA_EXCEL";
                        if (!productoDAO.sumarStockEnConexion(conn, nuevo.getCodigoBarras(), cantPlanilla, origenStock, obs)) {
                            throw new SQLException("No se pudo cargar stock inicial en fila " + fila.getNumeroFila());
                        }
                        fila.setEstadoValidacion("CREADO Y CARGADO (" + cantPlanilla.stripTrailingZeros().toPlainString() + ")");
                    } else {
                        fila.setEstadoValidacion("CREADO (Stock inicial: 0)");
                    }
                    procesados++;
                }
            }

            conn.commit();
            conn.setAutoCommit(true);
            return procesados;
        } catch (SQLException ex) {
            LOGGER.error("Error transaccional al importar planilla Excel '{}' (ejecutando Rollback)", nombreArchivo,
                    ex);
            for (int i = 0; i < filas.size(); i++) {
                filas.get(i).setEstadoValidacion(estadosPrevios.get(i));
            }
            if (conn != null) {
                try {
                    conn.rollback();
                    conn.setAutoCommit(true);
                } catch (SQLException exRoll) {
                    LOGGER.error("Error en rollback de importación Excel", exRoll);
                }
            }
            return 0;
        }
    }

    // =========================================================================
    // SECCIÓN 3: PUNTO DE VENTA — LÓGICA DE PRODUCTOS PESABLES Y DESCUENTOS
    // =========================================================================

    public Venta getVentaEnCurso() {
        return ventaEnCurso;
    }

    public void iniciarNuevaVenta() {
        this.ventaEnCurso = new Venta();
    }

    public double calcularKilosDesdeMonto(double montoIngresadoPesos, double precioPorKilo) {
        if (montoIngresadoPesos <= 0 || precioPorKilo <= 0) {
            return 0.0;
        }
        return MonedaUtil.calcularKilosDesdeMonto(
                MonedaUtil.redondearMoneda(montoIngresadoPesos),
                MonedaUtil.redondearMoneda(precioPorKilo)).doubleValue();
    }

    public int calcularGramosDesdeMonto(double montoIngresadoPesos, double precioPorKilo) {
        if (montoIngresadoPesos <= 0 || precioPorKilo <= 0) {
            return 0;
        }
        return MonedaUtil.calcularGramosDesdeMonto(
                MonedaUtil.redondearMoneda(montoIngresadoPesos),
                MonedaUtil.redondearMoneda(precioPorKilo));
    }

    public String agregarProductoPesablePorMonto(String codigoBarras, double montoIngresadoPesos) {
        if (codigoBarras == null || codigoBarras.trim().isEmpty()) {
            return "ERROR: Código de barras inválido.";
        }
        if (Double.isNaN(montoIngresadoPesos) || Double.isInfinite(montoIngresadoPesos) || montoIngresadoPesos <= 0) {
            return "ERROR: Debe ingresar un monto en pesos mayor a $0.00.";
        }

        BigDecimal montoRedondeado = MonedaUtil.redondearMoneda(montoIngresadoPesos);
        if (montoRedondeado.compareTo(BigDecimal.ZERO) <= 0) {
            return "ERROR: Debe ingresar un monto en pesos mayor a $0.00.";
        }

        Producto prod = productoDAO.buscarPorCodigoBarras(codigoBarras.trim());
        if (prod == null || !prod.isActivo()) {
            return "ERROR: Producto no encontrado o dado de baja para el código [" + codigoBarras.trim() + "].";
        }
        BigDecimal precioKg = prod.getPrecioUnitarioDecimal();
        if (precioKg.compareTo(BigDecimal.ZERO) <= 0) {
            return "ERROR: El producto '" + prod.getNombre() + "' no tiene un precio por kilo válido.";
        }
        if (prod.getStockActualDecimal().compareTo(BigDecimal.ZERO) <= 0) {
            return "ERROR: No hay stock disponible de '" + prod.getNombre() + "'.";
        }

        BigDecimal kilosInferidos = MonedaUtil.calcularKilosDesdeMonto(montoRedondeado, precioKg);
        int gramosInferidos = MonedaUtil.calcularGramosDesdeMonto(montoRedondeado, precioKg);

        if (kilosInferidos.compareTo(BigDecimal.ZERO) <= 0) {
            return "ERROR: El monto ingresado es demasiado bajo para el precio por kilo del producto.";
        }

        List<DetalleVenta> items = ventaEnCurso.getDetalles();
        BigDecimal kilosAcumuladosEnCarrito = MonedaUtil.CERO_PESO;
        for (int i = 0; i < items.size(); i++) {
            DetalleVenta item = items.get(i);
            if (item.getCodigoBarras().equals(prod.getCodigoBarras())) {
                kilosAcumuladosEnCarrito = kilosAcumuladosEnCarrito.add(item.getCantidadParaDescuentoStockDecimal());
            }
        }

        BigDecimal totalKilosSolicitados = MonedaUtil.redondearPeso(kilosAcumuladosEnCarrito.add(kilosInferidos));
        BigDecimal stockMaxTolerado = prod.getStockActualDecimal().add(MonedaUtil.TOLERANCIA_PESO);
        if (totalKilosSolicitados.compareTo(stockMaxTolerado) > 0) {
            return String.format(
                    "ERROR: Stock insuficiente de '%s'. Solicitado: %.3f Kg (%d gr) | Disponible en almacén: %.3f Kg.",
                    prod.getNombre(),
                    totalKilosSolicitados.doubleValue(),
                    Integer.valueOf(gramosInferidos),
                    prod.getStockActualDecimal().doubleValue());
        }

        DetalleVenta renglonPesable = DetalleVenta.crearDetallePorMontoPesableDecimal(
                prod.getCodigoBarras(),
                prod.getNombre(),
                montoRedondeado,
                precioKg,
                kilosInferidos,
                gramosInferidos);
        renglonPesable.setCostoUnitarioHistoricoDecimal(prod.getPrecioCostoDecimal());
        items.add(renglonPesable);
        ventaEnCurso.recalcularTotales();

        BigDecimal stockRestanteVirtual = MonedaUtil.maximoCeroPeso(
                prod.getStockActualDecimal().subtract(totalKilosSolicitados));
        return String.format(
                "OK: Agregado %s -> Monto: $ %.2f | Peso inferido: %.3f Kg (%d gr) | Stock restante: %.3f Kg.",
                prod.getNombre(),
                montoRedondeado.doubleValue(),
                kilosInferidos.doubleValue(),
                Integer.valueOf(gramosInferidos),
                stockRestanteVirtual.doubleValue());
    }

    public String escanearProductoEnVenta(String codigoBarras, int cantidad) {
        if (codigoBarras == null || codigoBarras.trim().isEmpty()) {
            return "ERROR: Escanee o ingrese un código de barras válido.";
        }
        if (cantidad <= 0) {
            return "ERROR: La cantidad a vender debe ser al menos 1 unidad.";
        }

        String codigoLimpio = codigoBarras.trim();
        Producto prod = productoDAO.buscarPorCodigoBarras(codigoLimpio);
        if (prod == null || !prod.isActivo()) {
            return "ERROR: Producto no encontrado o dado de baja para el código [" + codigoLimpio + "].";
        }

        List<DetalleVenta> items = ventaEnCurso.getDetalles();
        DetalleVenta detalleExistente = null;
        for (int i = 0; i < items.size(); i++) {
            DetalleVenta d = items.get(i);
            if (d.getCodigoBarras().equals(codigoLimpio) && !d.esItemPorPeso()) {
                detalleExistente = d;
                break;
            }
        }

        int cantidadYaEnCarrito = (detalleExistente != null) ? detalleExistente.getCantidad() : 0;
        int cantidadTotalSolicitada = cantidadYaEnCarrito + cantidad;

        if (BigDecimal.valueOf(cantidadTotalSolicitada).compareTo(prod.getStockActualDecimal()) > 0) {
            return String.format(
                    "ERROR: Stock insuficiente de '%s'. Disponible: %d u. (en ticket actual: %d u.).",
                    prod.getNombre(),
                    Integer.valueOf(prod.getStockActualDecimal().setScale(0, RoundingMode.HALF_UP).intValue()),
                    Integer.valueOf(cantidadYaEnCarrito));
        }

        DetalleVenta renglonActual;
        if (detalleExistente != null) {
            detalleExistente.setCategoria(prod.getCategoria());
            detalleExistente.setCostoUnitarioHistoricoDecimal(prod.getPrecioCostoDecimal());
            detalleExistente.setCantidad(cantidadTotalSolicitada);
            renglonActual = detalleExistente;
        } else {
            DetalleVenta nuevoRenglon = new DetalleVenta(
                    prod.getCodigoBarras(),
                    prod.getNombre(),
                    prod.getCategoria(),
                    cantidad,
                    prod.getPrecioUnitarioDecimal());
            nuevoRenglon.setCostoUnitarioHistoricoDecimal(prod.getPrecioCostoDecimal());
            items.add(nuevoRenglon);
            renglonActual = nuevoRenglon;
        }

        ventaEnCurso.recalcularTotales();
        int stockRestanteVirtual = prod.getStockActualDecimal()
                .subtract(BigDecimal.valueOf(cantidadTotalSolicitada))
                .setScale(0, RoundingMode.HALF_UP)
                .intValue();
        String infoDescuento = renglonActual.tieneDescuentoAplicado()
                ? String.format(" | Descuento %.0f%% aplicado (-$%.2f)",
                        Double.valueOf(renglonActual.getPorcentajeDescuento()),
                        Double.valueOf(renglonActual.getMontoDescuento()))
                : "";
        return "OK: Agregado " + cantidad + " x " + prod.getNombre()
                + " ($" + String.format("%.2f", Double.valueOf(prod.getPrecioUnitario()))
                + ")" + infoDescuento + " | Stock restante luego de venta: " + stockRestanteVirtual + " u.";
    }

    public String modificarRenglonVenta(int indiceFila, double nuevoMontoOCantidad) {
        List<DetalleVenta> items = ventaEnCurso.getDetalles();
        if (indiceFila < 0 || indiceFila >= items.size()) {
            return "ERROR: Seleccione una fila válida de la venta.";
        }
        if (Double.isNaN(nuevoMontoOCantidad) || Double.isInfinite(nuevoMontoOCantidad)) {
            return "ERROR: Ingrese un valor numérico válido.";
        }
        if (nuevoMontoOCantidad <= 0) {
            items.remove(indiceFila);
            ventaEnCurso.recalcularTotales();
            return "OK: Producto retirado de la venta actual.";
        }

        DetalleVenta d = items.get(indiceFila);
        Producto prod = productoDAO.buscarPorCodigoBarras(d.getCodigoBarras());

        if (d.esItemPorPeso()) {
            BigDecimal precioKg = prod != null ? prod.getPrecioUnitarioDecimal()
                    : d.getPrecioUnitarioHistoricoDecimal();
            BigDecimal nuevoMonto = MonedaUtil.redondearMoneda(nuevoMontoOCantidad);
            BigDecimal nuevosKilos = MonedaUtil.calcularKilosDesdeMonto(nuevoMonto, precioKg);
            int nuevosGramos = MonedaUtil.calcularGramosDesdeMonto(nuevoMonto, precioKg);

            // Sumar el peso de otros renglones del mismo producto ya cargados en el carrito
            BigDecimal kilosOtrosRenglones = MonedaUtil.CERO_PESO;
            for (int i = 0; i < items.size(); i++) {
                if (i != indiceFila && items.get(i).getCodigoBarras().equals(d.getCodigoBarras())) {
                    kilosOtrosRenglones = kilosOtrosRenglones.add(items.get(i).getCantidadParaDescuentoStockDecimal());
                }
            }
            BigDecimal totalKilosProducto = MonedaUtil.redondearPeso(kilosOtrosRenglones.add(nuevosKilos));

            if (prod != null
                    && totalKilosProducto.compareTo(prod.getStockActualDecimal().add(MonedaUtil.TOLERANCIA_PESO)) > 0) {
                BigDecimal disponibleRestante = MonedaUtil.maximoCeroPeso(
                        prod.getStockActualDecimal().subtract(kilosOtrosRenglones));
                return String.format("ERROR: Stock máximo disponible para este renglón de '%s': %.3f Kg.",
                        prod.getNombre(), disponibleRestante.doubleValue());
            }

            String nombreBase = prod != null ? prod.getNombre() : extraerNombreBaseSinSufijoPeso(d.getNombreProducto());
            d.setKilosVendidosDecimal(nuevosKilos);
            d.setGramosVendidos(nuevosGramos);
            d.setSubtotalDecimal(nuevoMonto);
            if (prod != null) {
                d.setCostoUnitarioHistoricoDecimal(prod.getPrecioCostoDecimal());
            }
            d.setNombreProducto(String.format("%s (%.3f Kg / %d gr)",
                    nombreBase, nuevosKilos.doubleValue(), Integer.valueOf(nuevosGramos)));
            ventaEnCurso.recalcularTotales();
            return String.format("OK: Monto actualizado a $ %.2f -> Peso inferido: %.3f Kg (%d gr).",
                    nuevoMonto.doubleValue(), nuevosKilos.doubleValue(), Integer.valueOf(nuevosGramos));
        } else {
            int nuevaCant = (int) Math.round(nuevoMontoOCantidad);
            if (nuevaCant <= 0) {
                items.remove(indiceFila);
                ventaEnCurso.recalcularTotales();
                return "OK: Producto retirado de la venta actual.";
            }
            if (prod != null && BigDecimal.valueOf(nuevaCant).compareTo(prod.getStockActualDecimal()) > 0) {
                return String.format("ERROR: Stock máximo disponible para '%s': %d u.",
                        prod.getNombre(),
                        Integer.valueOf(prod.getStockActualDecimal().setScale(0, RoundingMode.HALF_UP).intValue()));
            }
            if (prod != null) {
                d.setCategoria(prod.getCategoria());
            }
            d.setCantidad(nuevaCant);
            ventaEnCurso.recalcularTotales();
            String infoDescuento = d.tieneDescuentoAplicado()
                    ? String.format(" (Descuento %.0f%% aplicado: -$%.2f)",
                            Double.valueOf(d.getPorcentajeDescuento()),
                            Double.valueOf(d.getMontoDescuento()))
                    : "";
            return "OK: Cantidad actualizada a " + nuevaCant + " unidades." + infoDescuento;
        }
    }

    private String extraerNombreBaseSinSufijoPeso(String descripcion) {
        if (descripcion == null) {
            return "";
        }
        int idx = descripcion.lastIndexOf(" (");
        if (idx > 0 && descripcion.endsWith(" gr)")) {
            return descripcion.substring(0, idx);
        }
        return descripcion;
    }

    public void quitarRenglonDeVenta(int indiceFila) {
        List<DetalleVenta> items = ventaEnCurso.getDetalles();
        if (indiceFila >= 0 && indiceFila < items.size()) {
            items.remove(indiceFila);
            ventaEnCurso.recalcularTotales();
        }
    }

    // =========================================================================
    // SECCIÓN 4: COBROS CON MERCADO PAGO (QR ATENDIDO + POLLING) Y CIERRE SQL
    // =========================================================================

    public String generarReferenciaExternaMP() {
        String sufijo = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        return "POS-" + System.currentTimeMillis() + "-" + sufijo;
    }

    public ResultadoCobroMP publicarOrdenEnQrMercadoPago(String externalReference) {
        return publicarOrdenEnQrMercadoPago(externalReference, -1.0);
    }

    public ResultadoCobroMP publicarOrdenEnQrMercadoPago(String externalReference, double montoEspecifico) {
        ventaEnCurso.recalcularTotales();
        ventaEnCurso.setReferenciaExternaMP(externalReference);
        if (montoEspecifico > 0.0 && Math.abs(montoEspecifico - ventaEnCurso.getMontoTotal()) > 0.01) {
            Venta ventaParcial = new Venta();
            ventaParcial.setReferenciaExternaMP(externalReference);
            ventaParcial.getDetalles().add(new DetalleVenta(
                    "PAGO-MIXTO-QR",
                    "Pago parcial POS (Mixto)",
                    "",
                    1,
                    MonedaUtil.redondearMoneda(montoEspecifico)));
            ventaParcial.recalcularTotales();
            return mercadoPagoService.publicarOrdenEnQrFijo(ventaParcial, externalReference);
        }
        return mercadoPagoService.publicarOrdenEnQrFijo(ventaEnCurso, externalReference);
    }

    public ResultadoCobroMP consultarEstadoCobroQrMercadoPago(String externalReference) {
        return consultarEstadoCobroQrMercadoPago(externalReference, ventaEnCurso.getMontoTotal());
    }

    public ResultadoCobroMP consultarEstadoCobroQrMercadoPago(String externalReference, double montoEsperado) {
        return mercadoPagoService.consultarEstadoPagoPolling(externalReference, montoEsperado);
    }

    public void cancelarOrdenQrMercadoPago() {
        mercadoPagoService.cancelarOrdenEnQrFijo();
    }

    public Venta confirmarYFinalizarVenta(String metodoPago) {
        return confirmarYFinalizarVenta(metodoPago, null, null, null);
    }

    public Venta confirmarYFinalizarVenta(String metodoPago, Integer idClienteFiado) {
        return confirmarYFinalizarVenta(metodoPago, idClienteFiado, null, null);
    }

    /**
     * Registra la venta soportando pago simple, pago mixto ({@code pagosMixtos}) y
     * cálculo de vuelto en efectivo ({@code montoRecibidoEfectivo}), asociando
     * automáticamente el usuario en sesión y el turno de caja abierto si existe.
     */
    public Venta confirmarYFinalizarVenta(String metodoPago, Integer idClienteFiado,
            List<PagoVenta> pagosMixtos, BigDecimal montoRecibidoEfectivo) {
        if (ventaEnCurso.getDetalles().isEmpty()) {
            return null;
        }
        ventaEnCurso.recalcularTotales();
        BigDecimal totalVenta = ventaEnCurso.getMontoTotalDecimal();

        List<PagoVenta> pagosFinales = new ArrayList<>();
        BigDecimal totalFiado = MonedaUtil.CERO_MONEDA;
        BigDecimal totalEfectivo = MonedaUtil.CERO_MONEDA;
        String medioPrincipal = (metodoPago != null && !metodoPago.trim().isEmpty()) ? metodoPago.trim() : "EFECTIVO";

        if (pagosMixtos != null && !pagosMixtos.isEmpty()) {
            BigDecimal sumaPagos = MonedaUtil.CERO_MONEDA;
            for (int i = 0; i < pagosMixtos.size(); i++) {
                PagoVenta pv = pagosMixtos.get(i);
                if (pv == null || pv.getMontoDecimal().compareTo(BigDecimal.ZERO) <= 0) {
                    continue;
                }
                pagosFinales.add(pv);
                sumaPagos = sumaPagos.add(pv.getMontoDecimal());
                if ("FIADO".equalsIgnoreCase(pv.getMetodoPago())) {
                    totalFiado = totalFiado.add(pv.getMontoDecimal());
                }
                if ("EFECTIVO".equalsIgnoreCase(pv.getMetodoPago())) {
                    totalEfectivo = totalEfectivo.add(pv.getMontoDecimal());
                }
            }
            if (pagosFinales.isEmpty()
                    || sumaPagos.subtract(totalVenta).abs().compareTo(new BigDecimal("0.01")) > 0) {
                return null;
            }
            if (pagosFinales.size() > 1) {
                medioPrincipal = "MIXTO";
            } else {
                medioPrincipal = pagosFinales.get(0).getMetodoPago();
            }
        } else {
            if ("FIADO".equalsIgnoreCase(medioPrincipal)) {
                totalFiado = totalVenta;
            } else if ("EFECTIVO".equalsIgnoreCase(medioPrincipal)) {
                totalEfectivo = totalVenta;
            }
            pagosFinales.add(new PagoVenta(medioPrincipal, totalVenta, ventaEnCurso.getReferenciaExternaMP()));
        }

        ventaEnCurso.setMetodoPago(medioPrincipal);
        ventaEnCurso.setPagos(pagosFinales);

        if (totalFiado.compareTo(BigDecimal.ZERO) > 0) {
            if (idClienteFiado == null || idClienteFiado.intValue() <= 0) {
                return null;
            }
            ClienteDeudor cli = clienteDeudorDAO.buscarPorId(idClienteFiado.intValue());
            if (cli == null) {
                return null;
            }
            ventaEnCurso.setIdCliente(idClienteFiado);
            ventaEnCurso.setNombreCliente(cli.getNombreCompleto());
            ventaEnCurso.setEstadoPago(Venta.ESTADO_PENDIENTE_PAGO);
            ventaEnCurso.setSaldoPendienteDecimal(MonedaUtil.redondearMoneda(totalFiado));
        } else {
            ventaEnCurso.setIdCliente(null);
            ventaEnCurso.setNombreCliente("");
            ventaEnCurso.setEstadoPago(Venta.ESTADO_PAGADA);
            ventaEnCurso.setSaldoPendienteDecimal(MonedaUtil.CERO_MONEDA);
        }

        // Calcular recibido y vuelto si hubo tramo en efectivo
        if (totalEfectivo.compareTo(BigDecimal.ZERO) > 0 && montoRecibidoEfectivo != null
                && montoRecibidoEfectivo.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal recibido = MonedaUtil.redondearMoneda(montoRecibidoEfectivo);
            if (recibido.compareTo(totalEfectivo) < 0) {
                return null;
            }
            ventaEnCurso.setMontoRecibidoDecimal(recibido);
            ventaEnCurso.setVueltoDecimal(MonedaUtil.maximoCeroMoneda(recibido.subtract(totalEfectivo)));
        } else {
            ventaEnCurso.setMontoRecibidoDecimal(MonedaUtil.CERO_MONEDA);
            ventaEnCurso.setVueltoDecimal(MonedaUtil.CERO_MONEDA);
        }

        // Auditoría de usuario y turno de caja activo
        if (usuarioActual != null) {
            ventaEnCurso.setIdUsuario(Integer.valueOf(usuarioActual.getIdUsuario()));
            ventaEnCurso.setUsuarioNombre(usuarioActual.getUsername());
        }
        CajaTurno turnoAbierto = cajaTurnoDAO.obtenerTurnoAbierto();
        if (turnoAbierto != null) {
            ventaEnCurso.setIdTurno(Integer.valueOf(turnoAbierto.getIdTurno()));
        }

        // Fijar la fecha y hora exacta en el instante real de confirmación del cobro
        ventaEnCurso.setFechaHora(new Timestamp(System.currentTimeMillis()));

        int idGenerado = ventaDAO.registrarVentaTransaccional(ventaEnCurso);
        if (idGenerado > 0) {
            Venta ventaCerrada = ventaEnCurso;
            this.ventaEnCurso = new Venta();
            return ventaCerrada;
        }
        return null;
    }

    public String anularTicketVenta(int idVenta, String motivo, String usuarioAutorizador) {
        if (idVenta <= 0) {
            return "ERROR: Seleccione un ticket válido para anular.";
        }
        if (motivo == null || motivo.trim().length() < 3) {
            return "ERROR: Debe ingresar un motivo de anulación (mínimo 3 caracteres).";
        }
        String autor = (usuarioAutorizador != null && !usuarioAutorizador.trim().isEmpty())
                ? usuarioAutorizador.trim()
                : (usuarioActual != null ? usuarioActual.getUsername() : "admin");
        boolean ok = ventaDAO.anularVentaTransaccional(idVenta, motivo.trim(), autor);
        if (ok) {
            return "OK: Ticket #" + idVenta + " anulado correctamente. Stock reintegrado y métricas actualizadas.";
        }
        return "ERROR: No se pudo anular el ticket #" + idVenta + " (verifique que exista y no esté ya anulado).";
    }

    public Venta buscarVentaPorId(int idVenta) {
        return ventaDAO.buscarVentaPorId(idVenta);
    }

    public List<Venta> obtenerUltimasVentas(int limite) {
        return ventaDAO.listarUltimasVentas(limite);
    }

    /**
     * Obtiene todos los tickets emitidos en una fecha específica sin límite de
     * visualización.
     */

    public List<Venta> obtenerVentasPorFecha(LocalDate fecha) {
        return ventaDAO.listarVentasPorFecha(fecha);
    }

    // =========================================================================
    // SECCIÓN 5: CUENTAS CORRIENTES / DEUDORES ("FIADO" Y PAGOS PARCIALES)
    // =========================================================================

    public List<ClienteDeudor> obtenerClientesConDeuda() {
        return clienteDeudorDAO.listarClientesConDeuda();
    }

    public ClienteDeudor buscarClientePorId(int idCliente) {
        return clienteDeudorDAO.buscarPorId(idCliente);
    }

    public String registrarNuevoClienteDeudor(String nombreCompleto, String dni, String telefono, String direccion) {
        if (nombreCompleto == null || nombreCompleto.trim().isEmpty()) {
            return "ERROR: El nombre completo del cliente es obligatorio.";
        }
        String nomLimpio = nombreCompleto.trim();
        String dniLimpio = dni != null ? dni.trim() : "";

        if (!dniLimpio.isEmpty()) {
            ClienteDeudor dupDni = clienteDeudorDAO.buscarActivoPorDni(dniLimpio, -1);
            if (dupDni != null) {
                return "ERROR: Ya existe un cliente activo con el DNI '" + dniLimpio
                        + "' (" + dupDni.getNombreCompleto() + ").";
            }
        }
        ClienteDeudor dupNombre = clienteDeudorDAO.buscarActivoPorNombreExacto(nomLimpio, -1);
        if (dupNombre != null) {
            return "ERROR: Ya existe un cliente registrado como '" + dupNombre.getNombreCompleto()
                    + "' (ID #" + dupNombre.getIdCliente() + ").";
        }

        ClienteDeudor nuevo = new ClienteDeudor(
                0,
                nomLimpio,
                dniLimpio,
                telefono != null ? telefono.trim() : "",
                direccion != null ? direccion.trim() : "",
                true);
        int id = clienteDeudorDAO.insertarCliente(nuevo);
        if (id > 0) {
            return "OK: Cliente '" + nuevo.getNombreCompleto() + "' registrado con éxito (ID #" + id + ").";
        }
        return "ERROR: No se pudo registrar el cliente en la base de datos.";
    }

    public String actualizarClienteDeudor(int idCliente, String nombreCompleto,
            String dni, String telefono, String direccion) {
        if (idCliente <= 0) {
            return "ERROR: Cliente inválido.";
        }
        if (nombreCompleto == null || nombreCompleto.trim().isEmpty()) {
            return "ERROR: El nombre completo del cliente es obligatorio.";
        }
        String nomLimpio = nombreCompleto.trim();
        String dniLimpio = dni != null ? dni.trim() : "";

        if (!dniLimpio.isEmpty()) {
            ClienteDeudor dupDni = clienteDeudorDAO.buscarActivoPorDni(dniLimpio, idCliente);
            if (dupDni != null) {
                return "ERROR: El DNI '" + dniLimpio + "' ya está asignado a '" + dupDni.getNombreCompleto() + "'.";
            }
        }
        ClienteDeudor dupNombre = clienteDeudorDAO.buscarActivoPorNombreExacto(nomLimpio, idCliente);
        if (dupNombre != null) {
            return "ERROR: Ya existe otro cliente activo con el nombre '" + dupNombre.getNombreCompleto() + "'.";
        }

        ClienteDeudor editado = new ClienteDeudor(
                idCliente,
                nomLimpio,
                dniLimpio,
                telefono != null ? telefono.trim() : "",
                direccion != null ? direccion.trim() : "",
                true);
        if (clienteDeudorDAO.actualizarCliente(editado)) {
            return "OK: Datos del cliente '" + nomLimpio + "' actualizados correctamente.";
        }
        return "ERROR: No se pudieron actualizar los datos del cliente.";
    }

    public String darDeBajaClienteDeudor(int idCliente) {
        ClienteDeudor cli = clienteDeudorDAO.buscarPorId(idCliente);
        if (cli == null) {
            return "ERROR: No se encontró el cliente seleccionado.";
        }
        if (cli.getDeudaTotalActualDecimal().compareTo(BigDecimal.ZERO) > 0) {
            return String.format(
                    "ERROR: No se puede dar de baja a '%s' porque mantiene una deuda pendiente de $ %.2f.",
                    cli.getNombreCompleto(), Double.valueOf(cli.getDeudaTotalActual()));
        }
        if (clienteDeudorDAO.desactivarClienteSinDeuda(idCliente)) {
            return "OK: El cliente '" + cli.getNombreCompleto() + "' fue dado de baja (cuenta en $0.00).";
        }
        return "ERROR: No se pudo dar de baja al cliente.";
    }

    public List<Venta> obtenerTicketsPendientesDeCliente(int idCliente) {
        return clienteDeudorDAO.listarTicketsPendientesPorCliente(idCliente);
    }

    public List<Venta> obtenerHistorialCompletoVentasDeCliente(int idCliente) {
        return ventaDAO.listarHistorialVentasPorCliente(idCliente);
    }

    public List<PagoDeuda> obtenerHistorialPagosDeCliente(int idCliente) {
        return clienteDeudorDAO.listarHistorialPagosCliente(idCliente);
    }

    public PagoDeuda registrarPagoDeudaCliente(int idCliente, double montoEntregado,
            String metodoPago, String observacion) {
        CajaTurno turnoAbierto = cajaTurnoDAO.obtenerTurnoAbierto();
        Integer idTurno = (turnoAbierto != null) ? Integer.valueOf(turnoAbierto.getIdTurno()) : null;
        String nombreUsr = (usuarioActual != null) ? usuarioActual.getUsername() : "";
        return clienteDeudorDAO.registrarPagoParcialTransaccional(
                idCliente, montoEntregado, metodoPago, observacion, idTurno, nombreUsr);
    }

    // =========================================================================
    // SECCIÓN 6: MÉTRICAS DE NEGOCIO Y ANÁLISIS SEMANAL
    // =========================================================================

    public double obtenerMontoDiarioHoy() {
        return metricaDAO.obtenerMontoTotalDiario(LocalDate.now());
    }

    public double obtenerMontoSemanalActual() {
        return metricaDAO.obtenerMontoTotalSemanal(LocalDate.now());
    }

    public double obtenerMontoMensualActual() {
        return metricaDAO.obtenerMontoTotalMensual(LocalDate.now());
    }

    public double obtenerGananciaDiariaHoy() {
        return metricaDAO.obtenerGananciaNetaDiaria(LocalDate.now());
    }

    public double obtenerGananciaSemanalActual() {
        return metricaDAO.obtenerGananciaNetaSemanal(LocalDate.now());
    }

    public double obtenerGananciaMensualActual() {
        return metricaDAO.obtenerGananciaNetaMensual(LocalDate.now());
    }

    public double obtenerTotalFiadoPendiente() {
        return metricaDAO.obtenerTotalCuentasPorCobrarFiado();
    }

    public List<ResumenProductoVenta> obtenerProductosMenosVendidos(int limite) {
        return metricaDAO.obtenerProductosMenosVendidos(limite);
    }

    public List<ResumenProductoVenta> obtenerProductosMasVendidosEnPeriodo(LocalDate fechaInicio,
            LocalDate fechaFinInclusiva, int limite) {
        return metricaDAO.obtenerProductosMasVendidosEnPeriodo(fechaInicio, fechaFinInclusiva, limite);
    }

    public List<ResumenProductoVenta> obtenerProductosMasRentablesEnPeriodo(LocalDate fechaInicio,
            LocalDate fechaFinInclusiva, int limite) {
        return metricaDAO.obtenerProductosMasRentablesEnPeriodo(fechaInicio, fechaFinInclusiva, limite);
    }

    public List<ResumenProductoVenta> obtenerProductosMenosVendidosEnPeriodo(LocalDate fechaInicio,
            LocalDate fechaFinInclusiva, int limite) {
        return metricaDAO.obtenerProductosMenosVendidosEnPeriodo(fechaInicio, fechaFinInclusiva, limite);
    }

    public List<LocalDate> obtenerSemanasDisponiblesParaAnalisis() {
        return metricaDAO.listarLunesDeSemanasExistentes();
    }

    public List<ResumenMetricaDia> obtenerDesgloseDeSemana(LocalDate lunesSemana) {
        return metricaDAO.obtenerDesgloseSemanal(lunesSemana);
    }

    public ResumenMetricaDia determinarDiaMenosVendido(List<ResumenMetricaDia> desgloseSieteDias) {
        if (desgloseSieteDias == null || desgloseSieteDias.isEmpty()) {
            return null;
        }

        ResumenMetricaDia peorDia = desgloseSieteDias.get(0);
        for (int i = 1; i < desgloseSieteDias.size(); i++) {
            ResumenMetricaDia candidato = desgloseSieteDias.get(i);
            if (candidato.getMontoTotal() < peorDia.getMontoTotal()) {
                peorDia = candidato;
            } else if (Double.compare(candidato.getMontoTotal(), peorDia.getMontoTotal()) == 0) {
                if (candidato.getUnidadesVendidas() < peorDia.getUnidadesVendidas()) {
                    peorDia = candidato;
                }
            }
        }
        return peorDia;
    }

    public ResumenMetricaDia determinarDiaMasVendido(List<ResumenMetricaDia> desgloseSieteDias) {
        if (desgloseSieteDias == null || desgloseSieteDias.isEmpty()) {
            return null;
        }
        ResumenMetricaDia mejorDia = desgloseSieteDias.get(0);
        for (int i = 1; i < desgloseSieteDias.size(); i++) {
            ResumenMetricaDia candidato = desgloseSieteDias.get(i);
            if (candidato.getMontoTotal() > mejorDia.getMontoTotal()) {
                mejorDia = candidato;
            } else if (Double.compare(candidato.getMontoTotal(), mejorDia.getMontoTotal()) == 0) {
                if (candidato.getUnidadesVendidas() > mejorDia.getUnidadesVendidas()) {
                    mejorDia = candidato;
                }
            }
        }
        return mejorDia;
    }

    // =========================================================================
    // SECCIÓN 7: USUARIOS, AUTENTICACIÓN Y ROLES
    // =========================================================================

    public Usuario iniciarSesion(String username, char[] password) {
        Usuario autenticado = usuarioDAO.autenticar(username, password);
        if (autenticado != null) {
            this.usuarioActual = autenticado;
        }
        return autenticado;
    }

    public void cerrarSesion() {
        this.usuarioActual = null;
    }

    public Usuario getUsuarioActual() {
        return usuarioActual;
    }

    public boolean esAdminActual() {
        return usuarioActual != null && usuarioActual.esAdmin();
    }

    public boolean esEncargadoActual() {
        return usuarioActual != null && usuarioActual.esEncargado();
    }

    public boolean puedeGestionarProductosActual() {
        return usuarioActual != null && usuarioActual.puedeGestionarProductos();
    }

    public Usuario verificarCredencialesAdmin(String username, char[] password) {
        Usuario u = usuarioDAO.autenticar(username, password);
        return (u != null && u.esAdmin()) ? u : null;
    }

    public List<Usuario> listarUsuarios() {
        return usuarioDAO.listarTodos();
    }

    public String crearUsuario(String username, String nombreCompleto, String rol, char[] password) {
        if (username == null || username.trim().length() < 3) {
            return "ERROR: El nombre de usuario debe tener al menos 3 caracteres.";
        }
        if (nombreCompleto == null || nombreCompleto.trim().isEmpty()) {
            return "ERROR: El nombre completo es obligatorio.";
        }
        if (password == null || password.length < 4) {
            return "ERROR: La contraseña debe tener al menos 4 caracteres.";
        }
        if (usuarioDAO.buscarPorUsername(username.trim()) != null) {
            return "ERROR: Ya existe un usuario registrado con el nombre '" + username.trim() + "'.";
        }
        int id = usuarioDAO.crearUsuario(username.trim(), nombreCompleto.trim(), rol, password, false);
        if (id > 0) {
            return "OK: Usuario '" + username.trim().toLowerCase() + "' creado con éxito.";
        }
        return "ERROR: No se pudo crear el usuario en la base de datos.";
    }

    public String actualizarUsuario(int idUsuario, String nombreCompleto, String rol, boolean activo) {
        Usuario existente = usuarioDAO.buscarPorId(idUsuario);
        if (existente == null) {
            return "ERROR: Usuario no encontrado.";
        }
        if (nombreCompleto == null || nombreCompleto.trim().isEmpty()) {
            return "ERROR: El nombre completo es obligatorio.";
        }
        boolean pierdeAdmin = existente.esAdmin() && existente.isActivo()
                && (!Usuario.ROL_ADMIN.equalsIgnoreCase(rol) || !activo);
        if (pierdeAdmin && usuarioDAO.contarAdminsActivos() <= 1) {
            return "ERROR: No se puede desactivar ni quitar permisos al último Administrador activo.";
        }
        if (usuarioDAO.actualizarUsuario(idUsuario, nombreCompleto.trim(), rol, activo)) {
            if (usuarioActual != null && usuarioActual.getIdUsuario() == idUsuario) {
                usuarioActual = usuarioDAO.buscarPorId(idUsuario);
            }
            return "OK: Usuario '" + existente.getUsername() + "' actualizado correctamente.";
        }
        return "ERROR: No se pudo actualizar el usuario.";
    }

    public String cambiarPasswordUsuario(int idUsuario, char[] nuevaPassword) {
        if (nuevaPassword == null || nuevaPassword.length < 4) {
            return "ERROR: La nueva contraseña debe tener al menos 4 caracteres.";
        }
        if (usuarioDAO.cambiarPassword(idUsuario, nuevaPassword, false)) {
            if (usuarioActual != null && usuarioActual.getIdUsuario() == idUsuario) {
                usuarioActual.setDebeCambiarClave(false);
            }
            return "OK: Contraseña actualizada correctamente.";
        }
        return "ERROR: No se pudo cambiar la contraseña.";
    }

    // =========================================================================
    // SECCIÓN 8: CONFIGURACIÓN DEL NEGOCIO, PROMOCIONES Y BACKUPS
    // =========================================================================

    public ConfiguracionNegocio getConfiguracionNegocio() {
        if (configuracionActual == null) {
            configuracionActual = configuracionDAO.cargarConfiguracion();
        }
        return configuracionActual;
    }

    public ConfiguracionNegocio recargarConfiguracionNegocio() {
        this.configuracionActual = configuracionDAO.cargarConfiguracion();
        return this.configuracionActual;
    }

    public String guardarConfiguracionNegocio(ConfiguracionNegocio nuevaCfg) {
        if (nuevaCfg == null) {
            return "ERROR: Configuración inválida.";
        }
        if (configuracionDAO.guardarConfiguracion(nuevaCfg)) {
            this.configuracionActual = nuevaCfg;
            return "OK: Configuración guardada y aplicada correctamente.";
        }
        return "ERROR: No se pudo guardar la configuración en la base de datos.";
    }

    public List<PromocionCategoria> listarPromociones() {
        return configuracionDAO.listarPromociones();
    }

    public String guardarPromocion(PromocionCategoria promo) {
        if (promo == null || promo.getCategoria().isEmpty()) {
            return "ERROR: Debe indicar una categoría válida.";
        }
        if (promo.getCantidadMinima() < 1) {
            return "ERROR: La cantidad mínima debe ser al menos 1.";
        }
        if (promo.getPorcentajeDescuentoDecimal().compareTo(BigDecimal.ZERO) <= 0
                || promo.getPorcentajeDescuentoDecimal().compareTo(MonedaUtil.CIEN) >= 0) {
            return "ERROR: El porcentaje de descuento debe estar entre 0.01% y 99.99%.";
        }
        if (promo.getIdPromocion() <= 0) {
            int id = configuracionDAO.insertarPromocion(promo);
            return id > 0 ? "OK: Promoción creada correctamente." : "ERROR: No se pudo crear la promoción.";
        } else {
            return configuracionDAO.actualizarPromocion(promo)
                    ? "OK: Promoción actualizada correctamente."
                    : "ERROR: No se pudo actualizar la promoción.";
        }
    }

    public String eliminarPromocion(int idPromocion) {
        return configuracionDAO.eliminarPromocion(idPromocion)
                ? "OK: Promoción eliminada correctamente."
                : "ERROR: No se pudo eliminar la promoción.";
    }

    public File ejecutarBackupAhora() {
        return ConexionBD.realizarBackupAutomatico();
    }

    public String validarBackupCompatible(File archivoBackup) {
        return ConexionBD.validarArchivoBackupCompatible(archivoBackup);
    }

    public String restaurarBackupDesdeArchivo(File archivoBackup) {
        String rta = ConexionBD.restaurarBackupDesdeArchivo(archivoBackup);
        if (rta.startsWith("OK:")) {
            this.ventaEnCurso = new Venta();
            this.configuracionActual = this.configuracionDAO.cargarConfiguracion();
            if (this.usuarioActual != null) {
                Usuario actualizado = this.usuarioDAO.buscarPorUsername(this.usuarioActual.getUsername());
                if (actualizado != null && actualizado.isActivo()) {
                    this.usuarioActual = actualizado;
                }
            }
        }
        return rta;
    }

    // =========================================================================
    // SECCIÓN 9: APERTURA, MOVIMIENTOS Y CIERRE / ARQUEO DE CAJA
    // =========================================================================

    public CajaTurno obtenerTurnoCajaAbierto() {
        return cajaTurnoDAO.obtenerTurnoAbierto();
    }

    /**
     * Devuelve el efectivo estimado disponible en el turno de caja abierto actual,
     * o {@code null} si la caja se encuentra cerrada.
     */
    public BigDecimal obtenerEfectivoEsperadoEnCajaAbierta() {
        CajaTurno abierto = cajaTurnoDAO.obtenerTurnoAbierto();
        if (abierto == null) {
            return null;
        }
        ResumenArqueoCaja arqueo = cajaTurnoDAO.calcularArqueo(abierto.getIdTurno());
        return arqueo != null ? arqueo.getEfectivoEsperadoDecimal() : abierto.getMontoInicialEfectivoDecimal();
    }

    public String abrirTurnoCaja(double montoInicialEfectivo) {
        if (Double.isNaN(montoInicialEfectivo) || Double.isInfinite(montoInicialEfectivo) || montoInicialEfectivo < 0) {
            return "ERROR: El fondo inicial de caja no puede ser negativo.";
        }
        if (cajaTurnoDAO.obtenerTurnoAbierto() != null) {
            return "ERROR: Ya existe un turno de caja abierto.";
        }
        Integer idUsr = usuarioActual != null ? Integer.valueOf(usuarioActual.getIdUsuario()) : null;
        String nomUsr = usuarioActual != null ? usuarioActual.getUsername() : "admin";
        CajaTurno abierto = cajaTurnoDAO.abrirTurno(idUsr, nomUsr, MonedaUtil.redondearMoneda(montoInicialEfectivo));
        if (abierto != null) {
            return String.format("OK: Caja abierta (Turno #%d) con fondo inicial de $ %.2f.",
                    Integer.valueOf(abierto.getIdTurno()), Double.valueOf(abierto.getMontoInicialEfectivo()));
        }
        return "ERROR: No se pudo abrir el turno de caja.";
    }

    public String registrarMovimientoCaja(String tipo, double monto, String concepto) {
        CajaTurno abierto = cajaTurnoDAO.obtenerTurnoAbierto();
        if (abierto == null) {
            return "ERROR: Debe abrir un turno de caja antes de registrar movimientos.";
        }
        if (Double.isNaN(monto) || Double.isInfinite(monto) || monto <= 0) {
            return "ERROR: El monto del movimiento debe ser mayor a $0.00.";
        }
        if (concepto == null || concepto.trim().isEmpty()) {
            return "ERROR: Ingrese el concepto del movimiento (ej: Pago a proveedor, Cambio).";
        }
        String usr = usuarioActual != null ? usuarioActual.getUsername() : "admin";
        boolean ok = cajaTurnoDAO.registrarMovimientoManual(
                abierto.getIdTurno(), tipo, MonedaUtil.redondearMoneda(monto), concepto.trim(), usr);
        return ok ? "OK: Movimiento de caja registrado." : "ERROR: No se pudo registrar el movimiento.";
    }

    public List<MovimientoCaja> obtenerMovimientosTurnoCaja(int idTurno) {
        return cajaTurnoDAO.listarMovimientosDelTurno(idTurno);
    }

    public ResumenArqueoCaja calcularArqueoTurno(int idTurno) {
        return cajaTurnoDAO.calcularArqueo(idTurno);
    }

    public CajaTurno cerrarTurnoCaja(double efectivoContado, String observacion) {
        CajaTurno abierto = cajaTurnoDAO.obtenerTurnoAbierto();
        if (abierto == null || Double.isNaN(efectivoContado) || Double.isInfinite(efectivoContado)
                || efectivoContado < 0) {
            return null;
        }
        Integer idUsr = usuarioActual != null ? Integer.valueOf(usuarioActual.getIdUsuario()) : null;
        String nomUsr = usuarioActual != null ? usuarioActual.getUsername() : "admin";
        return cajaTurnoDAO.cerrarTurno(abierto.getIdTurno(), idUsr, nomUsr,
                MonedaUtil.redondearMoneda(efectivoContado), observacion);
    }

    public List<CajaTurno> obtenerHistorialTurnosCaja(int limite) {
        return cajaTurnoDAO.listarHistorialTurnos(limite);
    }

    // =========================================================================
    // SECCIÓN 10: FORMATEO E IMPRESIÓN DE TICKETS / RECIBOS (58mm / 80mm / PDF)
    // =========================================================================

    public String formatearTicketVenta(Venta venta) {
        return impresionTicketService.formatearTicketVenta(venta, getConfiguracionNegocio());
    }

    public String formatearReciboFiado(PagoDeuda recibo, String nombreCliente) {
        return impresionTicketService.formatearReciboFiado(recibo, nombreCliente, getConfiguracionNegocio());
    }

    public String formatearResumenArqueo(ResumenArqueoCaja arqueo) {
        return impresionTicketService.formatearResumenArqueo(arqueo, getConfiguracionNegocio());
    }

    public boolean imprimirComprobante(String textoComprobante, String nombreTrabajo) throws PrinterException {
        return impresionTicketService.imprimirTexto(textoComprobante, nombreTrabajo, getConfiguracionNegocio());
    }
}
