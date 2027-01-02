package almacen.integracion;

import almacen.conexion.ConexionBD;
import almacen.controlador.ControladorAlmacen;
import almacen.modelo.ModoAjustePrecio;
import almacen.modelo.ModoImportacionCatalogo;
import almacen.modelo.ModoRedondeoPrecio;
import almacen.modelo.Producto;
import almacen.modelo.ResumenMetricaDia;
import almacen.modelo.ResumenProductoVenta;
import almacen.modelo.Venta;
import almacen.modelo.VistaPreviaAjustePrecio;
import almacen.util.FilaCargaStock;
import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Suite de integración de la Fase 3 (Versión Pro):
 * - Módulo 3A: Precio de costo, margen de recargo, costo histórico congelado por renglón
 *   (unitarios y pesables), ganancia neta real y ranking de productos más rentables.
 */
class Fase3ProIntegracionTest {

    @TempDir
    Path carpetaTemporal;

    private ControladorAlmacen controlador;

    @BeforeEach
    void setUp() {
        ConexionBD.configurarCarpetaDatos(carpetaTemporal.toString());
        ConexionBD.inicializarBaseDeDatos();
        controlador = new ControladorAlmacen();
    }

    @AfterEach
    void tearDown() {
        ConexionBD.cerrarConexion();
    }

    @Test
    @DisplayName("3A: Persiste precio_costo, calcula margen sobre costo y precio sugerido por recargo")
    void precioCostoMargenYCalculoPorRecargo() {
        // Costo $1000 con 35% recargo -> Venta sugerida $1350.00
        BigDecimal sugerido = controlador.calcularPrecioVentaPorMargen(1000.00, 35.0);
        assertEquals(0, new BigDecimal("1350.00").compareTo(sugerido));

        assertTrue(controlador.guardarProducto(
                "7793001", "Café Molido 500g", "Almacén", 1350.00, 1000.00, 20.0, 3.0, false).startsWith("OK:"));

        Producto cafe = controlador.buscarProductoPorCodigo("7793001");
        assertNotNull(cafe);
        assertTrue(cafe.tienePrecioCosto());
        assertEquals(0, new BigDecimal("1000.00").compareTo(cafe.getPrecioCostoDecimal()));
        assertEquals(0, new BigDecimal("350.00").compareTo(cafe.getGananciaUnitariaDecimal()));
        assertEquals(35.0, cafe.getPorcentajeMargenSobreCosto(), 0.01);

        // Rechazar costo negativo
        assertTrue(controlador.guardarProducto(
                "7793002", "Invalido", "Almacén", 1000.00, -50.00, 5.0, 1.0, false).startsWith("ERROR:"));
    }

    @Test
    @DisplayName("3A: Congela costo histórico en unitarios y pesables, calcula ganancia real y excluye anuladas")
    void gananciaRealHistoricaYRankingMasRentables() {
        controlador.iniciarSesion("admin", "admin123".toCharArray());

        // Producto A (unitario): costo $1000, venta $1500 -> ganancia $500/u
        assertTrue(controlador.guardarProducto(
                "7793101", "Aceite Oliva", "Almacén", 1500.00, 1000.00, 20.0, 2.0, false).startsWith("OK:"));
        // Producto B (unitario alto volumen, bajo margen): costo $950, venta $1000 -> ganancia $50/u
        assertTrue(controlador.guardarProducto(
                "7793102", "Azúcar 1Kg", "Almacén", 1000.00, 950.00, 50.0, 5.0, false).startsWith("OK:"));
        // Producto C (pesable): costo $6000/Kg, venta $10000/Kg -> vender $2500 (0.250 Kg) => costo $1500, ganancia $1000
        assertTrue(controlador.guardarProducto(
                "2003103", "Jamón Crudo", "Fiambres", 10000.00, 6000.00, 10.0, 1.0, true).startsWith("OK:"));

        // Venta 1: 2 Aceites (venta $3000, costo $2000, gan $1000) + 5 Azúcar (venta $5000, costo $4750, gan $250)
        //        + $2500 Jamón Crudo (0.250 Kg -> costo $1500, gan $1000)
        // Total Venta 1: $10500 facturado | $8250 costo | $2250 ganancia real
        controlador.iniciarNuevaVenta();
        assertTrue(controlador.escanearProductoEnVenta("7793101", 2).startsWith("OK:"));
        assertTrue(controlador.escanearProductoEnVenta("7793102", 5).startsWith("OK:"));
        assertTrue(controlador.agregarProductoPesablePorMonto("2003103", 2500.00).startsWith("OK:"));
        Venta v1 = controlador.confirmarYFinalizarVenta("EFECTIVO");
        assertNotNull(v1);

        // Venta 2 que luego se anula: 2 Aceites (no debe sumar ni facturación ni ganancia)
        controlador.iniciarNuevaVenta();
        assertTrue(controlador.escanearProductoEnVenta("7793101", 2).startsWith("OK:"));
        Venta vAnulada = controlador.confirmarYFinalizarVenta("EFECTIVO");
        assertNotNull(vAnulada);
        assertTrue(controlador.anularTicketVenta(vAnulada.getIdVenta(), "Error prueba", "admin").startsWith("OK:"));

        // Subir el costo de Aceite a $1400 después de vender -> NO debe cambiar la ganancia histórica de Venta 1
        assertTrue(controlador.guardarProducto(
                "7793101", "Aceite Oliva", "Almacén", 1500.00, 1400.00, 18.0, 2.0, false).startsWith("OK:"));

        assertEquals(10500.00, controlador.obtenerMontoDiarioHoy(), 0.01);
        assertEquals(2250.00, controlador.obtenerGananciaDiariaHoy(), 0.01);
        assertEquals(2250.00, controlador.obtenerGananciaSemanalActual(), 0.01);
        assertEquals(2250.00, controlador.obtenerGananciaMensualActual(), 0.01);

        // Verificar que en Más Vendidos lidera Azúcar (5 u.), pero en Más Rentables lideran Aceite/Jamón ($1000 gan c/u) sobre Azúcar ($250)
        LocalDate hoy = LocalDate.now();
        List<ResumenProductoVenta> masVendidos = controlador.obtenerProductosMasVendidosEnPeriodo(hoy, hoy, 10);
        assertEquals("7793102", masVendidos.get(0).getCodigoBarras());

        List<ResumenProductoVenta> masRentables = controlador.obtenerProductosMasRentablesEnPeriodo(hoy, hoy, 10);
        assertEquals(3, masRentables.size());
        assertEquals(1000.00, masRentables.get(0).getGananciaNetaGenerada(), 0.01);
        assertEquals("7793102", masRentables.get(2).getCodigoBarras());
        assertEquals(250.00, masRentables.get(2).getGananciaNetaGenerada(), 0.01);

        // Verificar ganancia en el desglose semanal del día de hoy
        LocalDate lunes = hoy.minusDays(hoy.getDayOfWeek().getValue() - 1);
        List<ResumenMetricaDia> semana = controlador.obtenerDesgloseDeSemana(lunes);
        double sumaGananciaSemana = semana.stream().mapToDouble(ResumenMetricaDia::getGananciaNeta).sum();
        assertEquals(2250.00, sumaGananciaSemana, 0.01);
    }

    @Test
    @DisplayName("3A: 3 modos de Modificar Precios (Mantener %, Suma Fija, Precio Directo) y Vista Previa Antes -> Después")
    void tresModosAjustePreciosYVistaPreviaAntesDespues() {
        // Producto con compra $1000 y venta $1400 -> 40% de recargo exacto
        assertTrue(controlador.guardarProducto(
                "7793201", "Galletitas Vainilla", "Galletitas", 1400.00, 1000.00, 20.0, 2.0, false).startsWith("OK:"));
        // Producto sin costo base
        assertTrue(controlador.guardarProducto(
                "7793202", "Producto Sin Costo", "Almacén", 1000.00, 0.00, 10.0, 2.0, false).startsWith("OK:"));

        List<String> soloGalletitas = Arrays.asList("7793201");

        // MODO 1A: Mantener % de recargo con nuevo costo $1200 (por defecto MAS_CERCANO, paso $50):
        // precioBruto = $1680.00 -> redondeado = $1700.00, pero porcentaje objetivo SE MANTIENE en 40.00%
        List<VistaPreviaAjustePrecio> prevM1 = controlador.previsualizarAjustePreciosEnLote(
                soloGalletitas, 1200.00, ModoAjustePrecio.MANTENER_MARGEN_NUEVO_COSTO, ModoRedondeoPrecio.MAS_CERCANO);
        assertEquals(1, prevM1.size());
        assertTrue(prevM1.get(0).isValido());
        assertEquals(0, new BigDecimal("1200.00").compareTo(prevM1.get(0).getCostoDespues()));
        assertEquals(0, new BigDecimal("1680.00").compareTo(prevM1.get(0).getVentaBrutaCalculada()));
        assertEquals(0, new BigDecimal("1700.00").compareTo(prevM1.get(0).getVentaDespues()));
        assertEquals(0, new BigDecimal("40.00").compareTo(prevM1.get(0).getPorcentajeObjetivoDespues()));

        assertTrue(controlador.aplicarAjustePreciosEnLote(
                soloGalletitas, 1200.00, ModoAjustePrecio.MANTENER_MARGEN_NUEVO_COSTO, ModoRedondeoPrecio.MAS_CERCANO).startsWith("OK:"));
        Producto trasM1 = controlador.buscarProductoPorCodigo("7793201");
        assertEquals(0, new BigDecimal("1200.00").compareTo(trasM1.getPrecioCostoDecimal()));
        assertEquals(0, new BigDecimal("1700.00").compareTo(trasM1.getPrecioUnitarioDecimal()));
        assertEquals(0, new BigDecimal("40.00").compareTo(trasM1.getPorcentajeGananciaObjetivoDecimal()),
                "El porcentaje de ganancia objetivo NO debe inflarse por el redondeo");

        // Si un producto no tiene costo base, Modo 1A debe marcar inválido en Vista Previa y rechazar el lote
        List<VistaPreviaAjustePrecio> prevSinCosto = controlador.previsualizarAjustePreciosEnLote(
                Arrays.asList("7793202"), 500.00, ModoAjustePrecio.MANTENER_MARGEN_NUEVO_COSTO);
        assertEquals(1, prevSinCosto.size());
        assertTrue(!prevSinCosto.get(0).isValido());
        assertTrue(controlador.aplicarAjustePreciosEnLote(
                Arrays.asList("7793202"), 500.00, ModoAjustePrecio.MANTENER_MARGEN_NUEVO_COSTO).startsWith("ERROR:"));

        // MODO 1B (Anti-bola de nieve): subir costo +10% ($1200 -> $1320) con SIN_REDONDEO.
        // Debe usar el 40.00% objetivo (1320 * 1.40 = $1848), NO el 41.67% inflado por el $1700 anterior.
        assertTrue(controlador.aplicarAjustePreciosEnLote(
                soloGalletitas, 10.0, ModoAjustePrecio.MANTENER_MARGEN_PORCENTAJE_COSTO, ModoRedondeoPrecio.SIN_REDONDEO).startsWith("OK:"));
        Producto trasM1b = controlador.buscarProductoPorCodigo("7793201");
        assertEquals(0, new BigDecimal("1320.00").compareTo(trasM1b.getPrecioCostoDecimal()));
        assertEquals(0, new BigDecimal("1848.00").compareTo(trasM1b.getPrecioUnitarioDecimal()));
        assertEquals(0, new BigDecimal("40.00").compareTo(trasM1b.getPorcentajeGananciaObjetivoDecimal()));

        // MODO 2: Suma fija +$200 al precio de venta ($1848 -> $2048, costo sigue $1320, margen se recalcula solo a +55.15%)
        assertTrue(controlador.aplicarAjustePreciosEnLote(
                soloGalletitas, 200.00, ModoAjustePrecio.SUMAR_MONTO).startsWith("OK:"));
        Producto trasM2 = controlador.buscarProductoPorCodigo("7793201");
        assertEquals(0, new BigDecimal("1320.00").compareTo(trasM2.getPrecioCostoDecimal()));
        assertEquals(0, new BigDecimal("2048.00").compareTo(trasM2.getPrecioUnitarioDecimal()));
        assertEquals(55.15, trasM2.getPorcentajeMargenSobreCosto(), 0.01);

        // MODO 3: Precio de venta directo =$2500 (costo sigue $1320, margen se recalcula solo a +89.39%)
        assertTrue(controlador.aplicarAjustePreciosEnLote(
                soloGalletitas, 2500.00, ModoAjustePrecio.FIJAR_PRECIO).startsWith("OK:"));
        Producto trasM3 = controlador.buscarProductoPorCodigo("7793201");
        assertEquals(0, new BigDecimal("1320.00").compareTo(trasM3.getPrecioCostoDecimal()));
        assertEquals(0, new BigDecimal("2500.00").compareTo(trasM3.getPrecioUnitarioDecimal()));
        assertEquals(89.39, trasM3.getPorcentajeMargenSobreCosto(), 0.01);
        assertEquals(89.39, trasM3.getPorcentajeGananciaObjetivoDecimal().doubleValue(), 0.01,
                "Fijar precio de venta manualmente sí actualiza el porcentaje objetivo");
    }

    @Test
    @DisplayName("3A: Actualización individual con redondeo preserva % objetivo y evita efecto bola de nieve")
    void ajusteIndividualConRedondeoSinBolaDeNieve() {
        // Compra $1000, Venta $1400 -> objetivo 40%
        assertTrue(controlador.guardarProducto(
                "7793301", "Yerba Mate 500g", "Almacén", 1400.00, 1000.00, 15.0, 2.0, false).startsWith("OK:"));

        // Suba 1 individual: costo $1100 con HACIA_ARRIBA -> bruto $1540 -> redondeado $1550 (margen real 40.91%, obj sigue 40%)
        VistaPreviaAjustePrecio sim1 = controlador.simularAjusteIndividualPorCosto(
                "7793301", 1100.00, ModoRedondeoPrecio.HACIA_ARRIBA);
        assertNotNull(sim1);
        assertEquals(0, new BigDecimal("1540.00").compareTo(sim1.getVentaBrutaCalculada()));
        assertEquals(0, new BigDecimal("1550.00").compareTo(sim1.getVentaDespues()));
        assertEquals(0, new BigDecimal("40.00").compareTo(sim1.getPorcentajeObjetivoDespues()));

        assertTrue(controlador.guardarProducto(
                "7793301", "Yerba Mate 500g", "Almacén",
                sim1.getVentaDespues().doubleValue(), 1100.00, 15.0, 2.0, false,
                sim1.getPorcentajeObjetivoDespues()).startsWith("OK:"));

        // Suba 2 individual: costo $1200 con HACIA_ARRIBA -> usa 40.00% objetivo -> bruto $1680 -> redondeado $1700
        VistaPreviaAjustePrecio sim2 = controlador.simularAjusteIndividualPorCosto(
                "7793301", 1200.00, ModoRedondeoPrecio.HACIA_ARRIBA);
        assertNotNull(sim2);
        assertEquals(0, new BigDecimal("1680.00").compareTo(sim2.getVentaBrutaCalculada()));
        assertEquals(0, new BigDecimal("1700.00").compareTo(sim2.getVentaDespues()));
        assertEquals(0, new BigDecimal("40.00").compareTo(sim2.getPorcentajeObjetivoDespues()));
    }

    @Test
    @DisplayName("Importación inicial: genera plantilla CSV y la importa completa con recargo automático y redondeo comercial")
    void plantillaCsvGeneracionYRoundTripImportacionInicial() throws Exception {
        File plantilla = carpetaTemporal.resolve("plantilla_catalogo.csv").toFile();
        controlador.generarPlantillaCatalogoCsv(plantilla);
        assertTrue(plantilla.exists() && plantilla.length() > 0);

        // Previsualizar con SOLO_NUEVOS y recargo automático +40% (MAS_CERCANO) para filas sin precio_venta
        List<FilaCargaStock> preview = controlador.previsualizarImportacionCatalogo(
                plantilla,
                ModoImportacionCatalogo.SOLO_NUEVOS,
                true,
                40.0,
                ModoRedondeoPrecio.MAS_CERCANO);
        assertEquals(3, preview.size());

        // Fila 2 de la plantilla es Yerba Mate (compra $2800, venta vacía) -> 2800 * 1.40 = 3920 -> redondeo paso $100 -> $3900
        FilaCargaStock filaYerba = preview.get(1);
        assertEquals("7791111000222", filaYerba.getCodigoBarras());
        assertTrue(filaYerba.isPrecioCalculadoAutomaticamente());
        assertEquals(3900.00, filaYerba.getPrecioVentaEfectivo(), 0.01);
        assertEquals(0, new BigDecimal("40.00").compareTo(filaYerba.getPorcentajeObjetivoCalculado()));

        int procesados = controlador.aplicarImportacionCatalogo(
                preview, plantilla.getName(), ModoImportacionCatalogo.SOLO_NUEVOS);
        assertEquals(3, procesados);

        Producto coca = controlador.buscarProductoPorCodigo("7790895000111");
        assertNotNull(coca);
        assertEquals("Bebidas", coca.getCategoria());
        assertEquals(2100.00, coca.getPrecioCosto(), 0.01);
        assertEquals(3000.00, coca.getPrecioUnitario(), 0.01);
        assertEquals(24.0, coca.getStockActual(), 0.001);
        assertEquals(6.0, coca.getStockMinimo(), 0.001);
        assertFalse(coca.esProductoPesable());

        Producto yerba = controlador.buscarProductoPorCodigo("7791111000222");
        assertNotNull(yerba);
        assertEquals(2800.00, yerba.getPrecioCosto(), 0.01);
        assertEquals(3900.00, yerba.getPrecioUnitario(), 0.01);
        assertEquals(0, new BigDecimal("40.00").compareTo(yerba.getPorcentajeGananciaObjetivoDecimal()),
                "Debe conservar el 40.00% objetivo sin contaminación del redondeo");

        Producto queso = controlador.buscarProductoPorCodigo("2000101");
        assertNotNull(queso);
        assertTrue(queso.esProductoPesable());
        assertEquals(8.5, queso.getStockActual(), 0.001);
        assertEquals(2.0, queso.getStockMinimo(), 0.001);
    }

    @Test
    @DisplayName("Importación inicial: modos SOLO_NUEVOS (stock 0 + omite existentes + filtra errores) y CREAR_Y_REEMPLAZAR")
    void importacionCatalogoModosSoloNuevosYReemplazarYStockCero() throws Exception {
        // Producto ya existente en el sistema
        assertTrue(controlador.guardarProducto(
                "7799001", "Arroz Existente", "Almacén", 1000.00, 700.00, 10.0, 2.0, false).startsWith("OK:"));

        String csv = "codigo_barras;nombre;categoria;precio_compra;precio_venta;stock_actual;stock_minimo;es_pesable\n"
                + "7799001;Arroz Existente Nuevo Nombre;Almacén;900.00;1350.00;50;8;NO\n"
                + "7799002;Fideos Tirabuzón;Pastas;1200.00;;0;3;NO\n"
                + "7799003;Producto Sin Precio;Almacén;;;5;2;NO\n";

        Path archivoCsv = carpetaTemporal.resolve("catalogo_inicial.csv");
        Files.write(archivoCsv, csv.getBytes(StandardCharsets.UTF_8));

        // 1) Modo SOLO_NUEVOS con cálculo automático +40% (MAS_CERCANO):
        //    - 7799001 -> OMITIR (ya existe)
        //    - 7799002 -> NUEVO con stock 0, compra $1200, venta calc $1700 (bruto $1680, paso $50)
        //    - 7799003 -> ERROR (sin venta ni compra)
        List<FilaCargaStock> previewSoloNuevos = controlador.previsualizarImportacionCatalogo(
                archivoCsv.toFile(),
                ModoImportacionCatalogo.SOLO_NUEVOS,
                true,
                40.0,
                ModoRedondeoPrecio.MAS_CERCANO);
        assertEquals(3, previewSoloNuevos.size());
        assertEquals(FilaCargaStock.ACCION_OMITIR, previewSoloNuevos.get(0).getTipoAccionPreview());
        assertEquals(FilaCargaStock.ACCION_NUEVO, previewSoloNuevos.get(1).getTipoAccionPreview());
        assertEquals(FilaCargaStock.ACCION_ERROR, previewSoloNuevos.get(2).getTipoAccionPreview());

        int cargadosSoloNuevos = controlador.aplicarImportacionCatalogo(
                previewSoloNuevos, "catalogo_inicial.csv", ModoImportacionCatalogo.SOLO_NUEVOS);
        assertEquals(1, cargadosSoloNuevos);

        // Verificar que 7799001 NO se tocó
        Producto arrozIntacto = controlador.buscarProductoPorCodigo("7799001");
        assertEquals("Arroz Existente", arrozIntacto.getNombre());
        assertEquals(10.0, arrozIntacto.getStockActual(), 0.001);
        assertEquals(1000.00, arrozIntacto.getPrecioUnitario(), 0.01);

        // Verificar que 7799002 se creó con stock 0 y precio redondeado
        Producto fideos = controlador.buscarProductoPorCodigo("7799002");
        assertNotNull(fideos);
        assertEquals(0.0, fideos.getStockActual(), 0.001);
        assertEquals(3.0, fideos.getStockMinimo(), 0.001);
        assertEquals(1200.00, fideos.getPrecioCosto(), 0.01);
        assertEquals(1700.00, fideos.getPrecioUnitario(), 0.01);
        assertEquals(0, new BigDecimal("40.00").compareTo(fideos.getPorcentajeGananciaObjetivoDecimal()));

        // Verificar que el producto inválido no se creó
        assertNull(controlador.buscarProductoPorCodigo("7799003"));

        // 2) Ahora en modo CREAR_Y_REEMPLAZAR: debe reemplazar 7799001 con stock 50, costo 900 y venta 1350
        List<FilaCargaStock> previewReemplazar = controlador.previsualizarImportacionCatalogo(
                archivoCsv.toFile(),
                ModoImportacionCatalogo.CREAR_Y_REEMPLAZAR,
                true,
                40.0,
                ModoRedondeoPrecio.MAS_CERCANO);
        assertEquals(FilaCargaStock.ACCION_ACTUALIZAR, previewReemplazar.get(0).getTipoAccionPreview());

        int cargadosReemplazo = controlador.aplicarImportacionCatalogo(
                previewReemplazar, "catalogo_inicial.csv", ModoImportacionCatalogo.CREAR_Y_REEMPLAZAR);
        assertEquals(2, cargadosReemplazo);

        Producto arrozReemplazado = controlador.buscarProductoPorCodigo("7799001");
        assertEquals("Arroz Existente Nuevo Nombre", arrozReemplazado.getNombre());
        assertEquals(50.0, arrozReemplazado.getStockActual(), 0.001);
        assertEquals(8.0, arrozReemplazado.getStockMinimo(), 0.001);
        assertEquals(900.00, arrozReemplazado.getPrecioCosto(), 0.01);
        assertEquals(1350.00, arrozReemplazado.getPrecioUnitario(), 0.01);
    }

    @Test
    @DisplayName("Importación inicial: rechaza archivos .xls antiguos con mensaje claro de conversión")
    void importacionRechazaArchivoXlsAntiguoConMensajeClaro() throws Exception {
        Path archivoXls = carpetaTemporal.resolve("viejo_catalogo.xls");
        Files.write(archivoXls, "dummy".getBytes(StandardCharsets.UTF_8));

        IOException ex = assertThrows(IOException.class, () ->
                controlador.previsualizarImportacionCatalogo(
                        archivoXls.toFile(),
                        ModoImportacionCatalogo.SOLO_NUEVOS,
                        true,
                        35.0,
                        ModoRedondeoPrecio.MAS_CERCANO));
        assertTrue(ex.getMessage().contains(".xlsx") && ex.getMessage().contains(".csv"));
    }
}
