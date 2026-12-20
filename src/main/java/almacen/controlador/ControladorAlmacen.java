package almacen.controlador;

import almacen.conexion.ConexionBD;
import almacen.dao.ClienteDeudorDAO;
import almacen.dao.MetricaDAO;
import almacen.dao.ProductoDAO;
import almacen.dao.VentaDAO;
import almacen.modelo.ClienteDeudor;
import almacen.modelo.DetalleVenta;
import almacen.modelo.ModoAjustePrecio;
import almacen.modelo.PagoDeuda;
import almacen.modelo.Producto;
import almacen.modelo.ResultadoCobroMP;
import almacen.modelo.ResumenMetricaDia;
import almacen.modelo.ResumenProductoVenta;
import almacen.modelo.Venta;
import almacen.servicio.MercadoPagoService;
import almacen.util.FilaCargaStock;
import almacen.util.LectorPlanillaExcel;
import almacen.util.MonedaUtil;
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
    private final LectorPlanillaExcel lectorExcel;
    private final MercadoPagoService mercadoPagoService;
    private Venta ventaEnCurso;

    public ControladorAlmacen() {
        this.productoDAO = new ProductoDAO();
        this.ventaDAO = new VentaDAO();
        this.clienteDeudorDAO = new ClienteDeudorDAO();
        this.metricaDAO = new MetricaDAO();
        this.lectorExcel = new LectorPlanillaExcel();
        this.mercadoPagoService = new MercadoPagoService();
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
        if (codigoBarras == null || codigoBarras.trim().isEmpty()) {
            return "ERROR: El código de barras es obligatorio.";
        }
        if (nombre == null || nombre.trim().isEmpty()) {
            return "ERROR: El nombre del producto es obligatorio.";
        }
        if (Double.isNaN(precioUnitario) || Double.isInfinite(precioUnitario) || precioUnitario <= 0) {
            return "ERROR: El precio debe ser mayor a $0.00.";
        }
        if (Double.isNaN(stockInicial) || Double.isInfinite(stockInicial) || stockInicial < 0) {
            return "ERROR: El stock no puede ser negativo.";
        }

        String codigoLimpio = codigoBarras.trim();
        String catLimpia = (categoria == null || categoria.trim().isEmpty()) ? "Almacén" : categoria.trim();
        BigDecimal precioDec = MonedaUtil.redondearMoneda(precioUnitario);
        BigDecimal stockDec = MonedaUtil.redondearPeso(stockInicial);
        BigDecimal minDec = MonedaUtil.maximoCeroPeso(MonedaUtil.redondearPeso(stockMinimo));

        if (precioDec.compareTo(BigDecimal.ZERO) <= 0) {
            return "ERROR: El precio debe ser mayor a $0.00.";
        }

        Producto existente = productoDAO.buscarPorCodigoBarras(codigoLimpio);

        if (existente == null) {
            Producto nuevo = new Producto(
                    codigoLimpio,
                    nombre.trim(),
                    catLimpia,
                    precioDec,
                    stockDec,
                    minDec,
                    esPesable,
                    true);
            boolean ok = productoDAO.insertarProducto(nuevo);
            if (ok) {
                return "OK: Producto '" + nuevo.getNombre() + "' registrado con éxito.";
            }
            return "ERROR: No se pudo guardar el producto en la base de datos.";
        } else {
            existente.setNombre(nombre.trim());
            existente.setCategoria(catLimpia);
            existente.setPrecioUnitarioDecimal(precioDec);
            existente.setStockActualDecimal(stockDec);
            existente.setStockMinimoDecimal(minDec);
            existente.setEsPesable(esPesable);
            boolean ok = productoDAO.actualizarProducto(existente);
            if (ok) {
                return "OK: Datos del producto '" + existente.getNombre() + "' actualizados correctamente.";
            }
            return "ERROR: No se pudo actualizar el producto existente.";
        }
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
        if (codigosBarras == null || codigosBarras.isEmpty()) {
            return "ERROR: Debe seleccionar al menos un producto para aplicar el ajuste.";
        }
        if (modo == null) {
            return "ERROR: Seleccione un modo de ajuste válido.";
        }
        if (Double.isNaN(monto) || Double.isInfinite(monto) || monto <= 0.0) {
            return "ERROR: El monto ingresado debe ser mayor a $0.00.";
        }

        int actualizados = productoDAO.actualizarPreciosMontoFijoEnLote(codigosBarras, monto, modo);
        if (actualizados < 0) {
            return "ERROR: Operación cancelada porque al menos un producto quedaría con precio $0.00 o negativo.";
        }
        if (actualizados == 0) {
            return "AVISO: No se encontraron productos activos para actualizar.";
        }

        String accionTxt;
        if (modo == ModoAjustePrecio.SUMAR_MONTO) {
            accionTxt = String.format("sumaron +$ %.2f a", Double.valueOf(monto));
        } else if (modo == ModoAjustePrecio.RESTAR_MONTO) {
            accionTxt = String.format("descontaron -$ %.2f en", Double.valueOf(monto));
        } else {
            accionTxt = String.format("fijó el precio de $ %.2f en", Double.valueOf(monto));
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
        if (p == null) {
            return "ERROR: No existe ningún producto con el código de barras '" + codigoBarras.trim() + "'.";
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

    public List<FilaCargaStock> previsualizarPlanillaExcel(File archivoExcel) throws IOException {
        List<FilaCargaStock> filas = lectorExcel.interpretarArchivo(archivoExcel);
        Map<String, Integer> primeraAparicionPorCodigo = new HashMap<>();
        Map<String, Double> precioVistoPorCodigo = new HashMap<>();

        for (int i = 0; i < filas.size(); i++) {
            FilaCargaStock fila = filas.get(i);
            String cod = fila.getCodigoBarras();
            Producto p = productoDAO.buscarPorCodigoBarras(cod);

            String avisoRepetido = "";
            if (primeraAparicionPorCodigo.containsKey(cod)) {
                int filaPrev = primeraAparicionPorCodigo.get(cod).intValue();
                double precioPrev = precioVistoPorCodigo.getOrDefault(cod, Double.valueOf(0.0)).doubleValue();
                if (fila.getNuevoPrecioOpcional() > 0 && precioPrev > 0
                        && Math.abs(fila.getNuevoPrecioOpcional() - precioPrev) > 0.009) {
                    avisoRepetido = " [AVISO: Código repetido de fila " + filaPrev + " con distinto precio]";
                } else {
                    avisoRepetido = " [Código repetido de fila " + filaPrev + ": acumula stock]";
                }
            } else {
                primeraAparicionPorCodigo.put(cod, Integer.valueOf(fila.getNumeroFila()));
            }
            if (fila.getNuevoPrecioOpcional() > 0) {
                precioVistoPorCodigo.put(cod, Double.valueOf(fila.getNuevoPrecioOpcional()));
            }

            if (p != null) {
                fila.setNombreProducto(p.getNombre());
                BigDecimal nuevo = p.getStockActualDecimal()
                        .add(MonedaUtil.redondearPeso(fila.getCantidadASumar()))
                        .setScale(3, RoundingMode.HALF_UP);
                fila.setEstadoValidacion("LISTO (Stock actual: " + p.getStockFormateado()
                        + " -> Nuevo: " + nuevo.toPlainString() + ")" + avisoRepetido);
            } else {
                if (fila.getNombreProducto() != null && !fila.getNombreProducto().isEmpty()
                        && fila.getNuevoPrecioOpcional() > 0) {
                    fila.setEstadoValidacion("NUEVO PRODUCTO A CREAR" + avisoRepetido);
                } else {
                    fila.setEstadoValidacion("CÓDIGO NO REGISTRADO EN ALMACÉN" + avisoRepetido);
                }
            }
        }
        return filas;
    }

    /**
     * Aplica toda la planilla Excel dentro de una única transacción SQL atómica
     * (ACID):
     * si ocurre un fallo a mitad del lote, revierte toda la importación evitando
     * cargas parciales
     * o duplicación de stock al reintentar.
     */
    public int aplicarCargaDesdeExcel(List<FilaCargaStock> filas, String nombreArchivo) {
        if (filas == null || filas.isEmpty()) {
            return 0;
        }

        Connection conn = null;
        List<String> estadosPrevios = new ArrayList<>(filas.size());
        for (int i = 0; i < filas.size(); i++) {
            estadosPrevios.add(filas.get(i).getEstadoValidacion());
        }

        try {
            conn = ConexionBD.obtenerConexion();
            conn.setAutoCommit(false);

            int actualizados = 0;
            for (int i = 0; i < filas.size(); i++) {
                FilaCargaStock fila = filas.get(i);
                BigDecimal cantSumar = MonedaUtil.redondearPeso(fila.getCantidadASumar());
                if (cantSumar.compareTo(BigDecimal.ZERO) <= 0) {
                    continue;
                }

                Producto existente = productoDAO.buscarPorCodigoBarrasEnConexion(conn, fila.getCodigoBarras());
                String obs = "Importado desde " + nombreArchivo + " (Fila " + fila.getNumeroFila() + ")";

                if (existente != null) {
                    if (fila.getNuevoPrecioOpcional() > 0) {
                        existente.setPrecioUnitarioDecimal(MonedaUtil.redondearMoneda(fila.getNuevoPrecioOpcional()));
                        productoDAO.actualizarProductoEnConexion(conn, existente);
                    }
                    boolean ok = productoDAO.sumarStockEnConexion(
                            conn,
                            existente.getCodigoBarras(),
                            cantSumar,
                            "PLANILLA_EXCEL",
                            obs);
                    if (!ok) {
                        throw new SQLException("No se pudo sumar stock en fila " + fila.getNumeroFila());
                    }
                    fila.setEstadoValidacion("CARGADO (+ " + cantSumar.stripTrailingZeros().toPlainString() + ")");
                    actualizados++;
                } else if (fila.getNombreProducto() != null && !fila.getNombreProducto().isEmpty()
                        && fila.getNuevoPrecioOpcional() > 0) {
                    String cat = (fila.getCategoria() != null && !fila.getCategoria().isEmpty())
                            ? fila.getCategoria()
                            : "Almacén";
                    Producto nuevo = new Producto(
                            fila.getCodigoBarras(),
                            fila.getNombreProducto(),
                            cat,
                            MonedaUtil.redondearMoneda(fila.getNuevoPrecioOpcional()),
                            MonedaUtil.CERO_PESO,
                            new BigDecimal("5.0000"),
                            Producto.inferirPesablePorCategoria(cat),
                            true);
                    if (!productoDAO.insertarProductoEnConexion(conn, nuevo)
                            || !productoDAO.sumarStockEnConexion(conn, nuevo.getCodigoBarras(), cantSumar,
                                    "PLANILLA_EXCEL", obs)) {
                        throw new SQLException(
                                "No se pudo crear y cargar producto nuevo en fila " + fila.getNumeroFila());
                    }
                    fila.setEstadoValidacion(
                            "CREADO Y CARGADO (" + cantSumar.stripTrailingZeros().toPlainString() + ")");
                    actualizados++;
                }
            }

            conn.commit();
            conn.setAutoCommit(true);
            return actualizados;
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
        if (prod == null) {
            return "ERROR: Producto no encontrado para el código [" + codigoBarras.trim() + "].";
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
        if (prod == null) {
            return "ERROR: Producto no encontrado para el código [" + codigoLimpio + "].";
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
            detalleExistente.setCantidad(cantidadTotalSolicitada);
            renglonActual = detalleExistente;
        } else {
            DetalleVenta nuevoRenglon = new DetalleVenta(
                    prod.getCodigoBarras(),
                    prod.getNombre(),
                    prod.getCategoria(),
                    cantidad,
                    prod.getPrecioUnitarioDecimal());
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
        ventaEnCurso.recalcularTotales();
        ventaEnCurso.setReferenciaExternaMP(externalReference);
        return mercadoPagoService.publicarOrdenEnQrFijo(ventaEnCurso, externalReference);
    }

    public ResultadoCobroMP consultarEstadoCobroQrMercadoPago(String externalReference) {
        return mercadoPagoService.consultarEstadoPagoPolling(externalReference, ventaEnCurso.getMontoTotal());
    }

    public void cancelarOrdenQrMercadoPago() {
        mercadoPagoService.cancelarOrdenEnQrFijo();
    }

    public Venta confirmarYFinalizarVenta(String metodoPago) {
        return confirmarYFinalizarVenta(metodoPago, null);
    }

    public Venta confirmarYFinalizarVenta(String metodoPago, Integer idClienteFiado) {
        if (ventaEnCurso.getDetalles().isEmpty()) {
            return null;
        }
        String medio = (metodoPago != null && !metodoPago.trim().isEmpty()) ? metodoPago.trim() : "EFECTIVO";
        ventaEnCurso.setMetodoPago(medio);
        ventaEnCurso.recalcularTotales();

        if ("FIADO".equalsIgnoreCase(medio)) {
            if (idClienteFiado == null || idClienteFiado.intValue() <= 0) {
                return null;
            }
            ClienteDeudor cli = clienteDeudorDAO.buscarPorId(idClienteFiado.intValue());
            if (cli == null) {
                return null;
            }
            ventaEnCurso.setIdCliente(idClienteFiado);
            ventaEnCurso.setNombreCliente(cli.getNombreCompleto());
            ventaEnCurso.setEstadoPago("PENDIENTE_PAGO");
            ventaEnCurso.setSaldoPendienteDecimal(ventaEnCurso.getMontoTotalDecimal());
        } else {
            ventaEnCurso.setIdCliente(null);
            ventaEnCurso.setNombreCliente("");
            ventaEnCurso.setEstadoPago("PAGADA");
            ventaEnCurso.setSaldoPendienteDecimal(MonedaUtil.CERO_MONEDA);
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
        return clienteDeudorDAO.registrarPagoParcialTransaccional(idCliente, montoEntregado, metodoPago, observacion);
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
}
