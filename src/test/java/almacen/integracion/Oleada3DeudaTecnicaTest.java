package almacen.integracion;

import almacen.conexion.ConexionBD;
import almacen.controlador.ControladorAlmacen;
import almacen.modelo.DetalleVenta;
import almacen.modelo.Producto;
import almacen.modelo.Venta;
import almacen.util.FilaCargaStock;
import almacen.util.LectorPlanillaExcel;
import almacen.util.MonedaUtil;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests de regresión e integración de la Oleada 3:
 * - Bandera explícita {@code es_pesable} desacoplada del nombre de categoría.
 * - Validación de stock acumulado al editar renglones pesables en el carrito.
 * - Carga masiva transaccional desde planilla CSV/Excel y defensa contra Zip Bombs.
 * - Precisión exacta {@link BigDecimal} y consultas con {@code LIMIT} / {@code RETURN_GENERATED_KEYS}.
 */
class Oleada3DeudaTecnicaTest {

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
    @DisplayName("Modalidad explícita es_pesable permite vender Panes/Snacks por unidad o Almacén por kilo")
    void banderaExplicitaEsPesablePersisteSinDependerDeCategoria() {
        // Pan Lactal en categoría "Panes", pero explícitamente POR UNIDAD (esPesable = false)
        assertTrue(controlador.guardarProducto(
                "7790100", "Pan Lactal Blanco", "Panes", 2800.00, 15.0, 3.0, false).startsWith("OK:"));
        // Yerba Suelta en categoría "Almacén", pero explícitamente PESABLE (esPesable = true)
        assertTrue(controlador.guardarProducto(
                "2000100", "Yerba Suelta Organica", "Almacén", 5000.00, 12.500, 2.0, true).startsWith("OK:"));

        Producto panLactal = controlador.buscarProductoPorCodigo("7790100");
        assertNotNull(panLactal);
        assertFalse(panLactal.esProductoPesable());
        assertEquals("15 u.", panLactal.getStockFormateado());

        Producto yerbaSuelta = controlador.buscarProductoPorCodigo("2000100");
        assertNotNull(yerbaSuelta);
        assertTrue(yerbaSuelta.esProductoPesable());
        assertEquals("12.500 Kg", yerbaSuelta.getStockFormateado());
    }

    @Test
    @DisplayName("Editar un renglón pesable valida la suma total de kilos de todos los renglones del mismo producto")
    void modificarRenglonPesableValidaStockAcumuladoEnCarrito() {
        // 1.000 Kg de stock total a $10000/Kg
        controlador.guardarProducto("2000555", "Jamon Cocido", "Fiambres", 10000.00, 1.000, 0.200, true);

        controlador.iniciarNuevaVenta();
        // Renglón 0: $6000 -> 0.600 Kg
        assertTrue(controlador.agregarProductoPesablePorMonto("2000555", 6000.00).startsWith("OK:"));
        // Renglón 1: $3000 -> 0.300 Kg (acumulado: 0.900 Kg <= 1.000 Kg)
        assertTrue(controlador.agregarProductoPesablePorMonto("2000555", 3000.00).startsWith("OK:"));

        // Intentar subir el renglón 1 a $5000 (0.500 Kg + 0.600 Kg del renglón 0 = 1.100 Kg > 1.000 Kg)
        String rechazo = controlador.modificarRenglonVenta(1, 5000.00);
        assertTrue(rechazo.startsWith("ERROR:"), "Debe rechazar porque la suma entre renglones supera el stock");

        // Subirlo a $4000 (0.400 Kg + 0.600 Kg = 1.000 Kg exacto) sí debe permitirse
        String permitido = controlador.modificarRenglonVenta(1, 4000.00);
        assertTrue(permitido.startsWith("OK:"));
        assertEquals(0, new BigDecimal("10000.00").compareTo(controlador.getVentaEnCurso().getMontoTotalDecimal()));
    }

    @Test
    @DisplayName("Importación desde planilla CSV aplica altas y sumas de stock de forma transaccional")
    void cargaPlanillaCsvTransaccional() throws IOException {
        controlador.guardarProducto("7790888", "Arroz Largo Fino", "Almacén", 1400.00, 10.0, 2.0, false);

        String csv = "Codigo;Producto;Cantidad;Precio\n"
                   + "7790888;Arroz Largo Fino;15;1550.00\n"
                   + "7790999;Lentejas Secas;20;1900.00\n";
        Path archivoCsv = carpetaTemporal.resolve("carga_test.csv");
        Files.writeString(archivoCsv, csv, StandardCharsets.UTF_8);

        List<FilaCargaStock> preview = controlador.previsualizarPlanillaExcel(archivoCsv.toFile());
        assertEquals(2, preview.size());

        int aplicados = controlador.aplicarCargaDesdeExcel(preview, "carga_test.csv");
        assertEquals(2, aplicados);

        Producto arroz = controlador.buscarProductoPorCodigo("7790888");
        assertEquals(0, new BigDecimal("25.0000").compareTo(arroz.getStockActualDecimal()));
        assertEquals(0, new BigDecimal("1550.00").compareTo(arroz.getPrecioUnitarioDecimal()));

        Producto lentejas = controlador.buscarProductoPorCodigo("7790999");
        assertNotNull(lentejas);
        assertEquals(0, new BigDecimal("20.0000").compareTo(lentejas.getStockActualDecimal()));
    }

    @Test
    @DisplayName("LectorPlanillaExcel rechaza archivos que superen el límite de tamaño permitido")
    void lectorExcelBloqueaFlujoExcesivo() throws Exception {
        // Verificar rechazo de un flujo descomprimido que excede el límite (defensa Zip Bomb)
        Class<?> claseLimite = Class.forName("almacen.util.LectorPlanillaExcel$InputStreamConLimite");
        Constructor<?> ctor = claseLimite.getDeclaredConstructor(InputStream.class, long.class);
        ctor.setAccessible(true);

        byte[] datos = new byte[1024];
        try (InputStream limitado = (InputStream) ctor.newInstance(new ByteArrayInputStream(datos), 512L)) {
            assertThrows(IOException.class, limitado::readAllBytes);
        }

        LectorPlanillaExcel lector = new LectorPlanillaExcel();
        assertThrows(IOException.class, () -> lector.interpretarArchivo(new File(carpetaTemporal.toFile(), "inexistente.xlsx")));
    }

    @Test
    @DisplayName("Aritmética BigDecimal elimina errores IEEE-754 y listarUltimasVentas respeta LIMIT y detalles en lote")
    void precisionBigDecimalYListadoConLimite() {
        // En punto flotante double clásico: 0.1 + 0.2 = 0.30000000000000004 y 19.99 * 3 puede desviar precisión
        Venta vMem = new Venta();
        vMem.getDetalles().add(new DetalleVenta("101", "Item A", "Almacén", 1, new BigDecimal("0.10")));
        vMem.getDetalles().add(new DetalleVenta("102", "Item B", "Almacén", 1, new BigDecimal("0.20")));
        vMem.getDetalles().add(new DetalleVenta("103", "Item C", "Almacén", 3, new BigDecimal("19.99")));
        vMem.recalcularTotales();

        assertEquals(new BigDecimal("60.27"), vMem.getMontoTotalDecimal());
        assertEquals(new BigDecimal("0.3333"),
                MonedaUtil.calcularKilosDesdeMonto(new BigDecimal("1000.00"), new BigDecimal("3000.00")));

        // Verificar generación de IDs con RETURN_GENERATED_KEYS y LIMIT SQL en listarUltimasVentas
        controlador.guardarProducto("7791111", "Sal Fina", "Almacén", 900.00, 30.0, 5.0, false);
        for (int i = 0; i < 4; i++) {
            controlador.iniciarNuevaVenta();
            controlador.escanearProductoEnVenta("7791111", 1);
            Venta cerrada = controlador.confirmarYFinalizarVenta("EFECTIVO");
            assertNotNull(cerrada);
            assertEquals(i + 1, cerrada.getIdVenta());
        }

        List<Venta> ultimasDos = controlador.obtenerUltimasVentas(2);
        assertEquals(2, ultimasDos.size());
        assertEquals(1, ultimasDos.get(0).getDetalles().size());
        assertEquals(1, ultimasDos.get(1).getDetalles().size());
    }
}
