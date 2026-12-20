package almacen.controlador;

import almacen.dao.ClienteDeudorDAO;
import almacen.dao.MetricaDAO;
import almacen.dao.ProductoDAO;
import almacen.dao.VentaDAO;
import almacen.modelo.ClienteDeudor;
import almacen.modelo.DetalleVenta;
import almacen.modelo.PagoDeuda;
import almacen.modelo.Producto;
import almacen.modelo.ResultadoCobroMP;
import almacen.modelo.ResumenMetricaDia;
import almacen.modelo.ResumenProductoVenta;
import almacen.modelo.Venta;
import almacen.servicio.MercadoPagoService;
import almacen.util.FilaCargaStock;
import almacen.util.LectorPlanillaExcel;
import java.io.File;
import java.io.IOException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Controlador central de la aplicación (Capa de Lógica de Negocio).
 * Coordina la interacción entre la Vista (Swing) y la capa DAO / Servicios REST:
 * <ul>
 *   <li><b>Lógica de Productos por Peso (Kilos/Gramos):</b> A partir del monto en pesos ($)
 *       que el cliente pagará por el artículo, infiere matemáticamente los kilos y gramos
 *       vendidos ({@code Monto Ingresado / Precio por Kilo}), registrándolos en el ticket
 *       y descontando la fracción exacta del inventario SQL.</li>
 *   <li><b>Reglas de Descuento en Ventas:</b> Aplica automáticamente un 8% de descuento sobre el
 *       subtotal de productos de la sección Higiene (4 o más unidades) y Galletitas (3 o más unidades).</li>
 *   <li><b>Cobros con Mercado Pago (QR Atendido):</b> Publica el carrito en el QR fijo de la caja
 *       y consulta periódicamente el estado del pago (Polling) mediante {@link MercadoPagoService}.</li>
 *   <li><b>Persistencia Transaccional (ACID):</b> Invoca a {@link VentaDAO} para guardar el ticket
 *       y descontar el stock en una única transacción SQL (Commit/Rollback).</li>
 * </ul>
 */
public class ControladorAlmacen {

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

    public String guardarProducto(String codigoBarras, String nombre, String categoria,
                                  double precioUnitario, double stockInicial, double stockMinimo) {
        if (codigoBarras == null || codigoBarras.trim().isEmpty()) {
            return "ERROR: El código de barras es obligatorio.";
        }
        if (nombre == null || nombre.trim().isEmpty()) {
            return "ERROR: El nombre del producto es obligatorio.";
        }
        if (precioUnitario <= 0) {
            return "ERROR: El precio debe ser mayor a $0.00.";
        }
        if (stockInicial < 0) {
            return "ERROR: El stock no puede ser negativo.";
        }

        String codigoLimpio = codigoBarras.trim();
        Producto existente = productoDAO.buscarPorCodigoBarras(codigoLimpio);

        if (existente == null) {
            Producto nuevo = new Producto(
                    codigoLimpio,
                    nombre.trim(),
                    (categoria == null || categoria.trim().isEmpty()) ? "Almacén" : categoria.trim(),
                    precioUnitario,
                    stockInicial,
                    stockMinimo < 0 ? 0 : stockMinimo,
                    true
            );
            boolean ok = productoDAO.insertarProducto(nuevo);
            if (ok) {
                return "OK: Producto '" + nuevo.getNombre() + "' registrado con éxito.";
            } else {
                return "ERROR: No se pudo guardar el producto en la base de datos.";
            }
        } else {
            existente.setNombre(nombre.trim());
            existente.setCategoria((categoria == null || categoria.trim().isEmpty()) ? "Almacén" : categoria.trim());
            existente.setPrecioUnitario(precioUnitario);
            existente.setStockActual(stockInicial);
            existente.setStockMinimo(stockMinimo < 0 ? 0 : stockMinimo);
            boolean ok = productoDAO.actualizarProducto(existente);
            if (ok) {
                return "OK: Datos del producto '" + existente.getNombre() + "' actualizados correctamente.";
            } else {
                return "ERROR: No se pudo actualizar el producto existente.";
            }
        }
    }

    /**
     * Actualiza masivamente en la base de datos el precio de todos los productos de la categoría
     * seleccionada aplicando un porcentaje de aumento o disminución, con validaciones para evitar
     * porcentajes inválidos o precios resultantes negativos.
     */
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

    // =========================================================================
    // SECCIÓN 2: CARGA DE STOCK MANUAL Y POR PLANILLA EXCEL
    // =========================================================================

    public String cargarStockManual(String codigoBarras, double cantidadASumar, String observacion) {
        if (codigoBarras == null || codigoBarras.trim().isEmpty()) {
            return "ERROR: Debe escanear o escribir un código de barras.";
        }
        if (cantidadASumar <= 0) {
            return "ERROR: La cantidad de stock a sumar debe ser mayor a cero.";
        }

        Producto p = productoDAO.buscarPorCodigoBarras(codigoBarras.trim());
        if (p == null) {
            return "ERROR: No existe ningún producto con el código de barras '" + codigoBarras.trim() + "'.";
        }

        String nota = (observacion == null || observacion.trim().isEmpty())
                ? "Ingreso manual por mostrador"
                : observacion.trim();
        boolean exito = productoDAO.sumarStock(p.getCodigoBarras(), cantidadASumar, "MANUAL", nota);
        if (exito) {
            double nuevoStock = Math.round((p.getStockActual() + cantidadASumar) * 10000.0) / 10000.0;
            String unidad = p.esProductoPesable() ? "Kg" : "u.";
            return String.format("OK: Se sumaron %.3f %s a '%s'. Stock resultante: %.3f %s.",
                    cantidadASumar, unidad, p.getNombre(), nuevoStock, unidad);
        } else {
            return "ERROR: Falló la actualización del stock en la base de datos.";
        }
    }

    public List<FilaCargaStock> previsualizarPlanillaExcel(File archivoExcel) throws IOException {
        List<FilaCargaStock> filas = lectorExcel.interpretarArchivo(archivoExcel);

        for (int i = 0; i < filas.size(); i++) {
            FilaCargaStock fila = filas.get(i);
            Producto p = productoDAO.buscarPorCodigoBarras(fila.getCodigoBarras());
            if (p != null) {
                fila.setNombreProducto(p.getNombre());
                double nuevo = Math.round((p.getStockActual() + fila.getCantidadASumar()) * 1000.0) / 1000.0;
                fila.setEstadoValidacion("LISTO (Stock actual: " + p.getStockFormateado()
                        + " -> Nuevo: " + nuevo + ")");
            } else {
                if (fila.getNombreProducto() != null && !fila.getNombreProducto().isEmpty()
                        && fila.getNuevoPrecioOpcional() > 0) {
                    fila.setEstadoValidacion("NUEVO PRODUCTO A CREAR");
                } else {
                    fila.setEstadoValidacion("CÓDIGO NO REGISTRADO EN ALMACÉN");
                }
            }
        }
        return filas;
    }

    public int aplicarCargaDesdeExcel(List<FilaCargaStock> filas, String nombreArchivo) {
        int actualizados = 0;
        for (int i = 0; i < filas.size(); i++) {
            FilaCargaStock fila = filas.get(i);
            Producto existente = productoDAO.buscarPorCodigoBarras(fila.getCodigoBarras());

            if (existente != null) {
                if (fila.getNuevoPrecioOpcional() > 0) {
                    existente.setPrecioUnitario(fila.getNuevoPrecioOpcional());
                    productoDAO.actualizarProducto(existente);
                }
                boolean ok = productoDAO.sumarStock(
                        existente.getCodigoBarras(),
                        fila.getCantidadASumar(),
                        "PLANILLA_EXCEL",
                        "Importado desde " + nombreArchivo + " (Fila " + fila.getNumeroFila() + ")"
                );
                if (ok) {
                    fila.setEstadoValidacion("CARGADO (+ " + fila.getCantidadASumar() + ")");
                    actualizados = actualizados + 1;
                }
            } else if (fila.getNombreProducto() != null && !fila.getNombreProducto().isEmpty()
                    && fila.getNuevoPrecioOpcional() > 0) {
                Producto nuevo = new Producto(
                        fila.getCodigoBarras(),
                        fila.getNombreProducto(),
                        fila.getCategoria(),
                        fila.getNuevoPrecioOpcional(),
                        fila.getCantidadASumar(),
                        5.0,
                        true
                );
                if (productoDAO.insertarProducto(nuevo)) {
                    fila.setEstadoValidacion("CREADO Y CARGADO (" + fila.getCantidadASumar() + ")");
                    actualizados = actualizados + 1;
                }
            }
        }
        return actualizados;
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

    /**
     * Infiere y calcula matemáticamente la cantidad exacta de KILOS vendidos a partir del
     * monto total en pesos ($) que el cliente abonará y el precio por kilo configurado en la BD:
     * <pre>
     *   Kilos Vendidos = Monto Ingresado ($) / Precio por Kilo ($/Kg)
     * </pre>
     *
     * @param montoIngresadoPesos Monto en pesos solicitado por el cliente (ej. $2500).
     * @param precioPorKilo       Precio por kilo configurado en la base de datos.
     * @return Cantidad exacta de kilos con precisión de 4 decimales (0.1 gr).
     */
    public double calcularKilosDesdeMonto(double montoIngresadoPesos, double precioPorKilo) {
        if (montoIngresadoPesos <= 0 || precioPorKilo <= 0) {
            return 0.0;
        }
        double kilos = montoIngresadoPesos / precioPorKilo;
        return Math.round(kilos * 10000.0) / 10000.0;
    }

    /**
     * Infiere y calcula matemáticamente la cantidad equivalente en GRAMOS a partir del
     * monto total en pesos ($) que el cliente abonará y el precio por kilo configurado en la BD:
     * <pre>
     *   Gramos Vendidos = round((Monto Ingresado / Precio por Kilo) * 1000)
     * </pre>
     */
    public int calcularGramosDesdeMonto(double montoIngresadoPesos, double precioPorKilo) {
        if (montoIngresadoPesos <= 0 || precioPorKilo <= 0) {
            return 0;
        }
        double kilosExactos = montoIngresadoPesos / precioPorKilo;
        return (int) Math.round(kilosExactos * 1000.0);
    }

    /**
     * Agrega al carrito un producto pesable (Carnicería, Fiambres, Verdulería, Panadería, etc.)
     * recibiendo únicamente el monto en pesos ($) que el cliente pagará por ese artículo.
     * Infiere matemáticamente los kilos y gramos vendidos ({@code Monto / PrecioPorKilo}),
     * valida el stock disponible y registra la fracción exacta en el renglón del ticket.
     *
     * @param codigoBarras        Código de barras del producto pesable.
     * @param montoIngresadoPesos Monto total en pesos ($) que el cliente abonará por el corte/artículo.
     * @return Mensaje de confirmación ("OK: ...") o de validación ("ERROR: ...").
     */
    public String agregarProductoPesablePorMonto(String codigoBarras, double montoIngresadoPesos) {
        if (codigoBarras == null || codigoBarras.trim().isEmpty()) {
            return "ERROR: Código de barras inválido.";
        }
        double montoRedondeado = Math.round(montoIngresadoPesos * 100.0) / 100.0;
        if (montoRedondeado <= 0) {
            return "ERROR: Debe ingresar un monto en pesos mayor a $0.00.";
        }

        Producto prod = productoDAO.buscarPorCodigoBarras(codigoBarras.trim());
        if (prod == null) {
            return "ERROR: Producto no encontrado para el código [" + codigoBarras.trim() + "].";
        }
        if (prod.getPrecioUnitario() <= 0) {
            return "ERROR: El producto '" + prod.getNombre() + "' no tiene un precio por kilo válido.";
        }
        if (prod.getStockActual() <= 0) {
            return "ERROR: No hay stock disponible de '" + prod.getNombre() + "'.";
        }

        // Cálculo matemático en la capa Lógica: Kilos = Monto Ingresado / Precio por Kilo
        double kilosInferidos = calcularKilosDesdeMonto(montoRedondeado, prod.getPrecioUnitario());
        int gramosInferidos = calcularGramosDesdeMonto(montoRedondeado, prod.getPrecioUnitario());

        if (kilosInferidos <= 0.0) {
            return "ERROR: El monto ingresado es demasiado bajo para el precio por kilo del producto.";
        }

        // Verificar disponibilidad acumulada en el carrito actual (en Kilos)
        List<DetalleVenta> items = ventaEnCurso.getDetalles();
        double kilosAcumuladosEnCarrito = 0.0;
        for (int i = 0; i < items.size(); i++) {
            DetalleVenta item = items.get(i);
            if (item.getCodigoBarras().equals(prod.getCodigoBarras())) {
                kilosAcumuladosEnCarrito += item.getCantidadParaDescuentoStock();
            }
        }

        double totalKilosSolicitados = Math.round((kilosAcumuladosEnCarrito + kilosInferidos) * 10000.0) / 10000.0;
        if (totalKilosSolicitados > (prod.getStockActual() + 0.0001)) {
            return String.format(
                    "ERROR: Stock insuficiente de '%s'. Solicitado: %.3f Kg (%d gr) | Disponible en almacén: %.3f Kg.",
                    prod.getNombre(), totalKilosSolicitados, gramosInferidos, prod.getStockActual()
            );
        }

        DetalleVenta renglonPesable = DetalleVenta.crearDetallePorMontoPesable(
                prod.getCodigoBarras(),
                prod.getNombre(),
                montoRedondeado,
                prod.getPrecioUnitario(),
                kilosInferidos,
                gramosInferidos
        );
        items.add(renglonPesable);
        ventaEnCurso.recalcularTotales();

        double stockRestanteVirtual = Math.max(0.0, prod.getStockActual() - totalKilosSolicitados);
        return String.format(
                "OK: Agregado %s -> Monto: $ %.2f | Peso inferido: %.3f Kg (%d gr) | Stock restante: %.3f Kg.",
                prod.getNombre(), montoRedondeado, kilosInferidos, gramosInferidos, stockRestanteVirtual
        );
    }

    /**
     * Procesa el escaneo de un producto estándar vendido por unidades y aplica automáticamente
     * las reglas de descuento por categoría y cantidad (Higiene >= 4 u. -> 8%, Galletitas >= 3 u. -> 8%).
     */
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

        if (cantidadTotalSolicitada > prod.getStockActual()) {
            return String.format(
                    "ERROR: Stock insuficiente de '%s'. Disponible: %d u. (en ticket actual: %d u.).",
                    prod.getNombre(), (int) Math.round(prod.getStockActual()), cantidadYaEnCarrito
            );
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
                    prod.getPrecioUnitario()
            );
            items.add(nuevoRenglon);
            renglonActual = nuevoRenglon;
        }

        ventaEnCurso.recalcularTotales();
        int stockRestanteVirtual = (int) Math.round(prod.getStockActual() - cantidadTotalSolicitada);
        String infoDescuento = renglonActual.tieneDescuentoAplicado()
                ? String.format(" | Descuento %.0f%% aplicado (-$%.2f)",
                        renglonActual.getPorcentajeDescuento(), renglonActual.getMontoDescuento())
                : "";
        return "OK: Agregado " + cantidad + " x " + prod.getNombre()
                + " ($" + String.format("%.2f", prod.getPrecioUnitario())
                + ")" + infoDescuento + " | Stock restante luego de venta: " + stockRestanteVirtual + " u.";
    }

    /**
     * Permite modificar un renglón ya cargado en el carrito:
     * - Si el renglón es un producto pesable, recibe el nuevo monto en pesos ($) y recalcula
     *   matemáticamente los kilos y gramos inferidos.
     * - Si el renglón es por unidad, actualiza la cantidad de unidades y recalcula automáticamente
     *   el descuento promocional si corresponde.
     */
    public String modificarRenglonVenta(int indiceFila, double nuevoMontoOCantidad) {
        List<DetalleVenta> items = ventaEnCurso.getDetalles();
        if (indiceFila < 0 || indiceFila >= items.size()) {
            return "ERROR: Seleccione una fila válida de la venta.";
        }
        if (nuevoMontoOCantidad <= 0) {
            items.remove(indiceFila);
            ventaEnCurso.recalcularTotales();
            return "OK: Producto retirado de la venta actual.";
        }

        DetalleVenta d = items.get(indiceFila);
        Producto prod = productoDAO.buscarPorCodigoBarras(d.getCodigoBarras());

        if (d.esItemPorPeso()) {
            double precioKg = prod != null ? prod.getPrecioUnitario() : d.getPrecioUnitarioHistorico();
            double nuevoMonto = Math.round(nuevoMontoOCantidad * 100.0) / 100.0;
            double nuevosKilos = calcularKilosDesdeMonto(nuevoMonto, precioKg);
            int nuevosGramos = calcularGramosDesdeMonto(nuevoMonto, precioKg);

            if (prod != null && nuevosKilos > (prod.getStockActual() + 0.0001)) {
                return String.format("ERROR: Stock máximo disponible para '%s': %.3f Kg.",
                        prod.getNombre(), prod.getStockActual());
            }

            String nombreBase = prod != null ? prod.getNombre() : d.getNombreProducto();
            d.setKilosVendidos(nuevosKilos);
            d.setGramosVendidos(nuevosGramos);
            d.setSubtotal(nuevoMonto);
            d.setNombreProducto(String.format("%s (%.3f Kg / %d gr)", nombreBase, nuevosKilos, nuevosGramos));
            ventaEnCurso.recalcularTotales();
            return String.format("OK: Monto actualizado a $ %.2f -> Peso inferido: %.3f Kg (%d gr).",
                    nuevoMonto, nuevosKilos, nuevosGramos);
        } else {
            int nuevaCant = (int) Math.round(nuevoMontoOCantidad);
            if (prod != null && nuevaCant > prod.getStockActual()) {
                return String.format("ERROR: Stock máximo disponible para '%s': %d u.",
                        prod.getNombre(), (int) Math.round(prod.getStockActual()));
            }
            if (prod != null) {
                d.setCategoria(prod.getCategoria());
            }
            d.setCantidad(nuevaCant);
            ventaEnCurso.recalcularTotales();
            String infoDescuento = d.tieneDescuentoAplicado()
                    ? String.format(" (Descuento %.0f%% aplicado: -$%.2f)",
                            d.getPorcentajeDescuento(), d.getMontoDescuento())
                    : "";
            return "OK: Cantidad actualizada a " + nuevaCant + " unidades." + infoDescuento;
        }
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

    /**
     * Genera un identificador único de referencia externa para vincular el ticket del POS
     * con la orden publicada en el QR de Mercado Pago.
     */
    public String generarReferenciaExternaMP() {
        String sufijo = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        return "POS-" + System.currentTimeMillis() + "-" + sufijo;
    }

    /**
     * Publica la orden actual en el QR fijo de Mercado Pago (Instore Orders).
     */
    public ResultadoCobroMP publicarOrdenEnQrMercadoPago(String externalReference) {
        ventaEnCurso.recalcularTotales();
        ventaEnCurso.setReferenciaExternaMP(externalReference);
        return mercadoPagoService.publicarOrdenEnQrFijo(ventaEnCurso, externalReference);
    }

    /**
     * Consulta el estado del cobro QR en Mercado Pago (ejecutado periódicamente desde el SwingWorker).
     */
    public ResultadoCobroMP consultarEstadoCobroQrMercadoPago(String externalReference) {
        return mercadoPagoService.consultarEstadoPagoPolling(externalReference, ventaEnCurso.getMontoTotal());
    }

    /**
     * Cancela la orden activa en el QR fijo de la caja si el cajero aborta la espera.
     */
    public void cancelarOrdenQrMercadoPago() {
        mercadoPagoService.cancelarOrdenEnQrFijo();
    }

    /**
     * Confirma una venta al contado o por Mercado Pago QR.
     */
    public Venta confirmarYFinalizarVenta(String metodoPago) {
        return confirmarYFinalizarVenta(metodoPago, null);
    }

    /**
     * Confirma y persiste la venta actual en una única transacción SQL (Commit/Rollback) en el DAO,
     * guardando el ticket y descontando el stock (incluyendo las fracciones calculadas de productos pesables).
     */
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
            ventaEnCurso.setSaldoPendiente(ventaEnCurso.getMontoTotal());
        } else {
            ventaEnCurso.setIdCliente(null);
            ventaEnCurso.setNombreCliente("");
            ventaEnCurso.setEstadoPago("PAGADA");
            ventaEnCurso.setSaldoPendiente(0.0);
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
        ClienteDeudor nuevo = new ClienteDeudor(
                0,
                nombreCompleto.trim(),
                dni != null ? dni.trim() : "",
                telefono != null ? telefono.trim() : "",
                direccion != null ? direccion.trim() : "",
                true
        );
        int id = clienteDeudorDAO.insertarCliente(nuevo);
        if (id > 0) {
            return "OK: Cliente '" + nuevo.getNombreCompleto() + "' registrado con éxito (ID #" + id + ").";
        }
        return "ERROR: No se pudo registrar el cliente en la base de datos.";
    }

    public List<Venta> obtenerTicketsPendientesDeCliente(int idCliente) {
        return clienteDeudorDAO.listarTicketsPendientesPorCliente(idCliente);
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
            } else if (candidato.getMontoTotal() == peorDia.getMontoTotal()) {
                if (candidato.getUnidadesVendidas() < peorDia.getUnidadesVendidas()) {
                    peorDia = candidato;
                }
            }
        }
        return peorDia;
    }
}
